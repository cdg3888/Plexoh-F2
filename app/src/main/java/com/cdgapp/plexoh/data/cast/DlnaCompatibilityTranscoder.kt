package com.cdgapp.plexoh.data.cast

import android.content.Context
import android.os.Build
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.cdgapp.plexoh.data.diagnostics.DiagnosticLogger
import com.cdgapp.plexoh.data.engines.ytdlp.YtDlpDownloadPolicy
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object DlnaCompatibilityTranscoder {
    private const val TAG = "DlnaCompatTranscoder"

    @Volatile
    private var activeProcess: Process? = null

    // Only one FFmpeg process may own activeProcess at a time.
    private val transcodeMutex = Mutex()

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

        val transcodeDir = File(context.cacheDir, "cast_transcode").apply { mkdirs() }
        val hashKey = Math.abs(localFile.absolutePath.hashCode().toLong()).toString() + "_" + localFile.lastModified()
        val outputFile = File(transcodeDir, "dlna_compat_$hashKey.mp4")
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

    fun cancelActiveTranscode() {
        runCatching {
            activeProcess?.destroyCompat()
            activeProcess = null
        }
    }

    private fun checkIfNeedsTranscode(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val pathLower = file.absolutePath.lowercase()
            if (pathLower.endsWith(".mkv") || pathLower.endsWith(".avi") || pathLower.endsWith(".mov")) {
                return true
            }
            var needsTranscode = false
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US).orEmpty()
                if (mime.startsWith("video/")) {
                    if (!mime.contains("avc") && !mime.contains("h264")) {
                        needsTranscode = true
                        break
                    }
                } else if (mime.startsWith("audio/")) {
                    if (!mime.contains("mp4a") && !mime.contains("mpeg") && !mime.contains("mp3")) {
                        needsTranscode = true
                        break
                    }
                }
            }
            needsTranscode
        } catch (_: Exception) {
            true
        } finally {
            runCatching { extractor.release() }
        }
    }

    private suspend fun runTranscode(context: Context, inputFile: File, outputFile: File): Boolean =
        transcodeMutex.withLock {
            runTranscodeLocked(context, inputFile, outputFile)
        }

    private fun runTranscodeLocked(context: Context, inputFile: File, outputFile: File): Boolean {
        runCatching { YoutubeDL.getInstance().init(context) }
        runCatching { FFmpeg.getInstance().init(context) }

        val nativeLibraryDir = context.applicationInfo.nativeLibraryDir
        val ffmpegBin = File(nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.isFile) {
            DiagnosticLogger.record("CastTranscoder", "No se encontró la biblioteca FFmpeg requerida")
            return false
        }

        val command = listOf(
            ffmpegBin.absolutePath, "-y",
            "-i", inputFile.absolutePath,
            "-c:v", "libx264", "-profile:v", "high", "-level", "4.1",
            "-pix_fmt", "yuv420p", "-preset", "ultrafast", "-crf", "23",
            "-c:a", "aac", "-b:a", "192k", "-ac", "2",
            "-movflags", "+frag_keyframe+empty_moov+default_base_moof",
            outputFile.absolutePath
        )

        var process: Process? = null
        return try {
            val pb = ProcessBuilder(command).redirectErrorStream(true)
            val env = pb.environment()
            val libPathList = YtDlpDownloadPolicy.buildProcessLibraryPath(nativeLibraryDir, context.noBackupFilesDir)
            env["LD_LIBRARY_PATH"] = libPathList.joinToString(":")
            env["TMPDIR"] = context.cacheDir.absolutePath

            val startedProcess = pb.start()
            process = startedProcess
            activeProcess = startedProcess

            // Drain FFmpeg output to avoid pipe deadlocks, but keep memory bounded.
            val outputLog = StringBuilder(4_096)
            startedProcess.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (outputLog.length < 8_192) {
                        outputLog.append(line.take(8_192 - outputLog.length)).append('\n')
                    }
                }
            }
            val exitCode = startedProcess.waitFor()
            val success = exitCode == 0 && outputFile.isFile && outputFile.length() > 0L
            if (!success) {
                runCatching { outputFile.delete() }
                DiagnosticLogger.record("CastTranscoder", "Transcodificación falló (código de salida $exitCode)")
            }
            success
        } catch (e: Exception) {
            process?.let { runCatching { it.destroyCompat() } }
            runCatching { outputFile.delete() }
            Log.w(TAG, "Transcode failed (${e.javaClass.simpleName})")
            DiagnosticLogger.record(
                "CastTranscoder",
                "Excepción en transcodificación (${e.javaClass.simpleName})"
            )
            false
        } finally {
            if (activeProcess === process) {
                activeProcess = null
            }
        }
    }

    private fun cleanOldCacheFiles(cacheDir: File) {
        runCatching {
            cacheDir.listFiles()?.forEach { file ->
                if (file.name.nameMatches("dlna_compat_") || file.name.nameMatches("dlna_src_")) {
                    val ageMs = System.currentTimeMillis() - file.lastModified()
                    if (ageMs > 24 * 3600 * 1000L || file.length() == 0L) {
                        runCatching { file.delete() }
                    }
                }
            }
            File(cacheDir, "cast_transcode").listFiles()?.forEach { file ->
                val ageMs = System.currentTimeMillis() - file.lastModified()
                if (ageMs > 24 * 3600 * 1000L || file.length() == 0L) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    private fun String.nameMatches(prefix: String) = this.startsWith(prefix)
}


private fun Process.destroyCompat() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        destroyForcibly()
    } else {
        destroy()
    }
}
