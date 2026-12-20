package com.cdgapp.plexoh.data.worker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream

object VideoThumbnailExtractor {

    private const val TAG = "VideoThumbnailExtractor"
    private const val GRID_STEPS = 16
    private const val BLACK_MEAN_LUMA_THRESHOLD = 18.0
    private const val BLACK_VARIANCE_THRESHOLD = 180.0
    private const val DARK_PIXEL_LUMA_THRESHOLD = 24.0
    private const val DARK_RATIO_THRESHOLD = 0.94

    fun isFrameMostlyBlack(bitmap: Bitmap): Boolean {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return true

        val startX = (width * 0.05f).toInt().coerceIn(0, width - 1)
        val endX = (width * 0.95f).toInt().coerceIn(startX, width - 1)
        val startY = (height * 0.05f).toInt().coerceIn(0, height - 1)
        val endY = (height * 0.95f).toInt().coerceIn(startY, height - 1)

        val spanX = (endX - startX).coerceAtLeast(1)
        val spanY = (endY - startY).coerceAtLeast(1)

        var count = 0
        var sum = 0.0
        var sumSq = 0.0
        var darkCount = 0

        for (gx in 0 until GRID_STEPS) {
            val x = (startX + (spanX * gx) / (GRID_STEPS - 1).coerceAtLeast(1)).coerceIn(0, width - 1)
            for (gy in 0 until GRID_STEPS) {
                val y = (startY + (spanY * gy) / (GRID_STEPS - 1).coerceAtLeast(1)).coerceIn(0, height - 1)
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                val luma = 0.299 * r + 0.587 * g + 0.114 * b
                sum += luma
                sumSq += luma * luma
                if (luma < DARK_PIXEL_LUMA_THRESHOLD) {
                    darkCount++
                }
                count++
            }
        }

        if (count == 0) return true
        val mean = sum / count
        val variance = (sumSq / count) - (mean * mean)
        val darkRatio = darkCount.toDouble() / count
        return (mean < BLACK_MEAN_LUMA_THRESHOLD && variance < BLACK_VARIANCE_THRESHOLD) ||
            (darkRatio >= DARK_RATIO_THRESHOLD && mean < 22.0)
    }

    fun isImageFileMostlyBlack(rawPath: String?): Boolean {
        val clean = rawPath?.trim()?.removePrefix("file://").orEmpty()
        if (clean.isBlank()) return true
        val file = File(clean)
        if (!file.isFile || file.length() <= 0L) return true
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
            ?: return true
        return try {
            isFrameMostlyBlack(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    fun sha256(input: String): String {
        return runCatching {
            val bytes = java.security.MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        }.getOrDefault(input.hashCode().toString())
    }

    /**
     * Extracts embedded cover art from an audio file and stores a bounded-size thumbnail.
     * Returns null when the container has no readable embedded picture.
     */
    fun extractEmbeddedAudioArtwork(
        context: Context,
        audioPathOrUri: String,
        thumbsDir: File,
        outputBaseName: String
    ): String? {
        val retriever = MediaMetadataRetriever()
        var bitmap: Bitmap? = null
        val outputFile = File(thumbsDir, "thumb_audio_${sha256(outputBaseName.ifBlank { audioPathOrUri })}.jpg")
        return try {
            if (!thumbsDir.isDirectory && !thumbsDir.mkdirs()) return null
            if (audioPathOrUri.startsWith("content://", ignoreCase = true)) {
                retriever.setDataSource(context, Uri.parse(audioPathOrUri))
            } else {
                retriever.setDataSource(audioPathOrUri.removePrefix("file://"))
            }
            val picture = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(picture, 0, picture.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 640 || bounds.outHeight / sampleSize > 640) {
                sampleSize *= 2
            }
            bitmap = BitmapFactory.decodeByteArray(
                picture,
                0,
                picture.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
            ) ?: return null

            outputFile.delete()
            FileOutputStream(outputFile).use { output ->
                if (!bitmap!!.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                    outputFile.delete()
                    return null
                }
            }
            outputFile.absolutePath.takeIf { outputFile.isFile && outputFile.length() > 0L }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo extraer la portada incrustada de $audioPathOrUri", e)
            null
        } finally {
            bitmap?.recycle()
            runCatching { retriever.release() }
        }
    }

    fun extractBestThumbnailFromVideo(
        context: Context,
        videoPathOrUri: String,
        thumbsDir: File,
        outputBaseName: String,
        versionSuffix: String = ""
    ): Pair<Long, String?> {
        val cleanPath = videoPathOrUri.removePrefix("file://")
        val file = File(cleanPath)
        val retriever = MediaMetadataRetriever()
        var durationSeconds = 0L
        var thumbPath: String? = null
        var bestFallbackBitmap: Bitmap? = null
        var bestFallbackLuma = -1.0
        val hashKey = sha256(outputBaseName.ifBlank { videoPathOrUri })

        try {
            val dataSourceUri = resolveContentUriForFile(context, cleanPath)
            if (dataSourceUri != null) {
                runCatching { retriever.setDataSource(context, dataSourceUri) }
            }
            if (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION) == null) {
                if (file.exists() && file.isFile) {
                    retriever.setDataSource(file.absolutePath)
                }
            }

            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            durationSeconds = durationMs / 1000L

            val candidateTimesUs = buildCandidateTimestampsUs(durationMs)
            var chosenBitmap: Bitmap? = null

            for (timeUs in candidateTimesUs) {
                val frame = runCatching {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                }.getOrNull() ?: continue

                if (!isFrameMostlyBlack(frame)) {
                    chosenBitmap = frame
                    break
                } else {
                    val luma = estimateMeanLuma(frame)
                    if (bestFallbackBitmap == null || luma > bestFallbackLuma) {
                        bestFallbackBitmap?.recycle()
                        bestFallbackBitmap = frame
                        bestFallbackLuma = luma
                    } else {
                        frame.recycle()
                    }
                }
            }

            val finalBitmap = chosenBitmap ?: bestFallbackBitmap
            if (finalBitmap != null) {
                try {
                    if (!thumbsDir.isDirectory) {
                        thumbsDir.mkdirs()
                    }
                    val thumbFile = File(thumbsDir, "thumb_${hashKey}${versionSuffix}.jpg")
                    FileOutputStream(thumbFile).use { out ->
                        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    thumbPath = thumbFile.absolutePath
                } finally {
                    if (finalBitmap !== bestFallbackBitmap) {
                        finalBitmap.recycle()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaMetadataRetriever falló para $videoPathOrUri", e)
        } finally {
            bestFallbackBitmap?.let { if (!it.isRecycled) it.recycle() }
            runCatching { retriever.release() }
        }

        // Fallback cascade: ThumbnailUtils
        if (thumbPath.isNullOrBlank() && file.exists()) {
            val fallbackBitmap = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    android.media.ThumbnailUtils.createVideoThumbnail(file, android.util.Size(512, 512), null)
                } else {
                    @Suppress("DEPRECATION")
                    android.media.ThumbnailUtils.createVideoThumbnail(file.absolutePath, android.provider.MediaStore.Images.Thumbnails.MINI_KIND)
                }
            }.getOrNull()

            if (fallbackBitmap != null) {
                try {
                    if (!thumbsDir.isDirectory) {
                        thumbsDir.mkdirs()
                    }
                    val thumbFile = File(thumbsDir, "thumb_${hashKey}${versionSuffix}.jpg")
                    FileOutputStream(thumbFile).use { out ->
                        fallbackBitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    thumbPath = thumbFile.absolutePath
                    if (durationSeconds == 0L) {
                        durationSeconds = 1L
                    }
                } finally {
                    fallbackBitmap.recycle()
                }
            }
        }

        // FFmpeg Fallback for AV1 / unsupported codecs or audio cover art
        if (thumbPath.isNullOrBlank() || isImageFileMostlyBlack(thumbPath)) {
            val ffmpegThumb = extractThumbnailWithFfmpeg(context, videoPathOrUri, thumbsDir, hashKey, versionSuffix)
            if (!ffmpegThumb.isNullOrBlank()) {
                thumbPath = ffmpegThumb
                if (durationSeconds == 0L) durationSeconds = 1L
            }
        }

        return durationSeconds to thumbPath
    }

    private fun extractThumbnailWithFfmpeg(
        context: Context,
        mediaPathOrUri: String,
        thumbsDir: File,
        hashKey: String,
        versionSuffix: String
    ): String? {
        val cleanPath = mediaPathOrUri.removePrefix("file://")
        val file = File(cleanPath)

        val pfd = if (mediaPathOrUri.startsWith("content://")) {
            runCatching { context.contentResolver.openFileDescriptor(Uri.parse(mediaPathOrUri), "r") }.getOrNull()
        } else null

        val inputArg = if (pfd != null) {
            "/proc/self/fd/${pfd.fd}"
        } else if (mediaPathOrUri.startsWith("content://")) {
            val tempFile = File(context.cacheDir, "ffmpeg_thumb_src_${System.currentTimeMillis()}.tmp")
            val copied = runCatching {
                context.contentResolver.openInputStream(Uri.parse(mediaPathOrUri))?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                }
            }.isSuccess
            if (copied && tempFile.isFile) tempFile.absolutePath else {
                pfd?.close()
                return null
            }
        } else {
            if (!file.exists()) {
                pfd?.close()
                return null
            }
            file.absolutePath
        }

        val nativeLibraryDir = context.applicationInfo.nativeLibraryDir
        val ffmpegBin = File(nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.isFile) {
            pfd?.close()
            return null
        }

        val thumbFile = File(thumbsDir, "thumb_${hashKey}${versionSuffix}.jpg")
        // This fallback is called specifically when the platform thumbnail is missing or black.
        // Reusing an existing file here would preserve the same broken thumbnail indefinitely.
        runCatching { thumbFile.delete() }

        val videoCommand = listOf(
            ffmpegBin.absolutePath,
            "-y",
            "-ss", "00:00:01",
            "-i", inputArg,
            "-vframes", "1",
            "-q:v", "2",
            thumbFile.absolutePath
        )

        val pb = ProcessBuilder(videoCommand).redirectErrorStream(true)
        pb.environment().apply {
            put(
                "LD_LIBRARY_PATH",
                com.cdgapp.plexoh.data.engines.ytdlp.YtDlpDownloadPolicy.buildProcessLibraryPath(nativeLibraryDir, context.noBackupFilesDir)
                    .joinToString(":")
            )
            put("TMPDIR", context.cacheDir.absolutePath)
        }

        return try {
            val process = pb.start()
            val logOutput = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()
            if (exitCode == 0 && thumbFile.isFile && thumbFile.length() > 0L) {
                thumbFile.absolutePath
            } else {
                val audioCommand = listOf(
                    ffmpegBin.absolutePath,
                    "-y",
                    "-i", inputArg,
                    "-an",
                    "-vcodec", "copy",
                    thumbFile.absolutePath
                )
                val audioPb = ProcessBuilder(audioCommand).redirectErrorStream(true)
                audioPb.environment().put("LD_LIBRARY_PATH", pb.environment()["LD_LIBRARY_PATH"].orEmpty())
                val audioProcess = audioPb.start()
                val audioLog = audioProcess.inputStream.bufferedReader().use { it.readText() }
                val audioExit = audioProcess.waitFor()
                if (audioExit == 0 && thumbFile.isFile && thumbFile.length() > 0L) {
                    thumbFile.absolutePath
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "FFmpeg fallback thumbnail extraction failed", e)
            null
        } finally {
            pfd?.close()
        }
    }

    private fun resolveContentUriForFile(context: Context, pathOrUri: String): Uri? {
        val clean = pathOrUri.removePrefix("file://")
        if (clean.startsWith("content://")) return Uri.parse(clean)
        val file = File(clean)
        if (!file.exists()) return null
        return runCatching {
            val collection = android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(android.provider.MediaStore.Video.Media._ID)
            val selection = "${android.provider.MediaStore.Video.Media.DATA} = ?"
            val args = arrayOf(file.absolutePath)
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media._ID))
                    Uri.withAppendedPath(collection, id.toString())
                } else null
            }
        }.getOrNull() ?: Uri.fromFile(file)
    }

    private fun buildCandidateTimestampsUs(durationMs: Long): List<Long> {
        val raw = if (durationMs > 3_000L) {
            val maxSeekMs = (durationMs - 250L).coerceAtLeast(500L)
            listOf(
                ((durationMs * 0.15).toLong()).coerceIn(500L, maxSeekMs) * 1_000L,
                ((durationMs * 0.25).toLong()).coerceIn(500L, maxSeekMs) * 1_000L,
                ((durationMs * 0.40).toLong()).coerceIn(500L, maxSeekMs) * 1_000L,
                1_000L.coerceAtMost(maxSeekMs) * 1_000L,
                3_000L.coerceAtMost(maxSeekMs) * 1_000L
            )
        } else if (durationMs > 0L) {
            listOf(
                (durationMs / 2L).coerceAtLeast(250L) * 1_000L,
                1_000_000L.coerceAtMost(durationMs * 1_000L),
                0L
            )
        } else {
            listOf(1_000_000L, 3_000_000L, 0L)
        }
        return raw.distinct()
    }

    private fun estimateMeanLuma(bitmap: Bitmap): Double {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return 0.0
        var sum = 0.0
        var count = 0
        for (gx in 0 until 8) {
            val x = ((width - 1) * gx) / 7
            for (gy in 0 until 8) {
                val y = ((height - 1) * gy) / 7
                val pixel = bitmap.getPixel(x, y)
                sum += 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }
}
