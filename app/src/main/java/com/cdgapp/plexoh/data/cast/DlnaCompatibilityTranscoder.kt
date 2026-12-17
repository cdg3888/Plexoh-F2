package com.cdgapp.plexoh.data.cast

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object DlnaCompatibilityTranscoder {
    private const val TAG = "DlnaCompatTranscoder"

    suspend fun prepareCompatibleFile(context: Context, rawPath: String): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(rawPath)
        val localFile = when {
            uri.scheme.equals("file", ignoreCase = true) -> File(uri.path ?: return@withContext rawPath)
            rawPath.startsWith("/") -> File(rawPath)
            else -> {
                if (uri.scheme.equals("content", ignoreCase = true)) {
                    val tempIn = File(context.cacheDir, "dlna_src_${System.currentTimeMillis()}.tmp")
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            tempIn.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                    if (tempIn.isFile && tempIn.length() > 0L) tempIn else return@withContext rawPath
                } else {
                    return@withContext rawPath
                }
            }
        }

        if (!localFile.isFile || !localFile.canRead()) return@withContext rawPath

        val needsTranscode = checkIfNeedsTranscode(localFile)
        if (!needsTranscode) {
            return@withContext localFile.absolutePath
        }

        cleanOldCacheFiles(context.cacheDir)

        val hashKey = Math.abs(localFile.absolutePath.hashCode().toLong()).toString() + "_" + localFile.lastModified()
        val outputFile = File(context.cacheDir, "dlna_compat_$hashKey.mp4")
        if (outputFile.isFile && outputFile.length() > 0L) {
            return@withContext outputFile.absolutePath
        }

        val success = runTranscode(context, localFile, outputFile)
        if (success && outputFile.isFile && outputFile.length() > 0L) {
            outputFile.absolutePath
        } else {
            localFile.absolutePath
        }
    }

    private fun checkIfNeedsTranscode(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var hasAv1OrVp9 = false
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US).orEmpty()
                if (mime.startsWith("video/")) {
                    if (mime.contains("av01") || mime.contains("av1") || mime.contains("vp9")) {
                        hasAv1OrVp9 = true
                        break
                    }
                }
            }
            hasAv1OrVp9
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun runTranscode(context: Context, inputFile: File, outputFile: File): Boolean {
        val nativeLibraryDir = context.applicationInfo.nativeLibraryDir
        val ffmpegBin = File(nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.isFile) return false

        val commands = listOf(
            listOf(
                ffmpegBin.absolutePath, "-y",
                "-i", inputFile.absolutePath,
                "-c:v", "h264_mediacodec",
                "-b:v", "4M",
                "-c:a", "aac",
                "-b:a", "192k",
                "-movflags", "+faststart",
                outputFile.absolutePath
            ),
            listOf(
                ffmpegBin.absolutePath, "-y",
                "-i", inputFile.absolutePath,
                "-c:v", "libx264",
                "-preset", "ultrafast",
                "-b:v", "4M",
                "-c:a", "aac",
                "-b:a", "192k",
                "-movflags", "+faststart",
                outputFile.absolutePath
            )
        )

        for (cmd in commands) {
            try {
                val pb = ProcessBuilder(cmd).redirectErrorStream(true)
                val process = pb.start()
                val exitCode = process.waitFor()
                if (exitCode == 0 && outputFile.isFile && outputFile.length() > 0L) {
                    return true
                }
            } catch (e: Exception) {
                Log.w(TAG, "Transcode command failed: $cmd", e)
            }
        }
        return false
    }

    private fun cleanOldCacheFiles(cacheDir: File) {
        runCatching {
            cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("dlna_compat_") || file.name.startsWith("dlna_src_")) {
                    val ageMs = System.currentTimeMillis() - file.lastModified()
                    if (ageMs > 24 * 3600 * 1000L || file.length() == 0L) {
                        runCatching { file.delete() }
                    }
                }
            }
        }
    }
}
