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
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

object VideoThumbnailExtractor {

    private const val TAG = "VideoThumbnailExtractor"
    private const val GRID_STEPS = 16
    private const val BLACK_MEAN_LUMA_THRESHOLD = 18.0
    private const val BLACK_VARIANCE_THRESHOLD = 180.0
    private const val DARK_PIXEL_LUMA_THRESHOLD = 24.0
    private const val DARK_RATIO_THRESHOLD = 0.94
    private const val MAX_CONTENT_URI_BYTES = 2L * 1024L * 1024L * 1024L
    private const val FFMPEG_ATTEMPT_TIMEOUT_SECONDS = 30L

    /** Copies no more than [maxBytes], returning false if the source exceeds that limit. */
    internal fun copyInputBounded(input: InputStream, output: OutputStream, maxBytes: Long): Boolean {
        require(maxBytes >= 0L) { "maxBytes must be non-negative" }
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var copied = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return true
            val remaining = maxBytes - copied
            if (read.toLong() > remaining) {
                if (remaining > 0L) output.write(buffer, 0, remaining.toInt())
                return false
            }
            output.write(buffer, 0, read)
            copied += read
        }
    }

    fun audioThumbnailsDir(context: Context): File =
        File(context.filesDir, "thumbnails/audio").apply { mkdirs() }

    fun videoThumbnailsDir(context: Context): File =
        File(context.filesDir, "thumbnails/video").apply { mkdirs() }

    fun imageThumbnailsDir(context: Context): File =
        File(context.filesDir, "thumbnails/images").apply { mkdirs() }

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

    internal fun resolveFilesystemPathOrNull(rawPath: String?): String? {
        val value = rawPath?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return null
        return when {
            uri.scheme.isNullOrBlank() -> value
            uri.scheme.equals("file", ignoreCase = true) && uri.authority.isNullOrBlank() ->
                uri.path?.takeIf { it.isNotBlank() }
            else -> null
        }
    }

    fun isImageFileReadable(rawPath: String?): Boolean {
        val clean = resolveFilesystemPathOrNull(rawPath) ?: return false
        val file = File(clean)
        if (!file.isFile || file.length() <= 0L) return false
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false

            // Decode a bounded sample as well as reading dimensions. Bounds-only checks can
            // accept truncated/corrupt thumbnails and prevent the library repair path from running.
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 128 || bounds.outHeight / sampleSize > 128) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return@runCatching false
            try {
                decoded.width > 0 && decoded.height > 0
            } finally {
                decoded.recycle()
            }
        }.getOrDefault(false)
    }

    fun isImageFileMostlyBlack(rawPath: String?): Boolean {
        val clean = resolveFilesystemPathOrNull(rawPath) ?: return true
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


    /** Returns true only when a generated thumbnail path is inside the managed thumbnail tree. */
    fun isThumbnailWithinRoot(candidate: File, root: File): Boolean = runCatching {
        val rootPath = root.canonicalPath.trimEnd(File.separatorChar) + File.separator
        candidate.canonicalPath.startsWith(rootPath)
    }.getOrDefault(false)

    /**
     * Writes a JPEG and returns true only if compression succeeded and the resulting file
     * contains a decodable image. Invalid or partial output is removed before returning false.
     */
    internal fun writeJpegThumbnail(bitmap: Bitmap, outputFile: File, quality: Int): Boolean {
        return try {
            val parent = outputFile.parentFile
            if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
                runCatching { outputFile.delete() }
                return false
            }

            runCatching { outputFile.delete() }
            val compressed = FileOutputStream(outputFile).use { output ->
                val success = bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(0, 100), output)
                output.flush()
                output.fd.sync()
                success
            }
            if (!compressed || !isValidJpegThumbnail(outputFile)) {
                runCatching { outputFile.delete() }
                false
            } else {
                true
            }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo escribir una miniatura JPEG válida: ${outputFile.name}", e)
            runCatching { outputFile.delete() }
            false
        }
    }

    /** Checks both JPEG dimensions and that Android can actually decode image pixels. */
    internal fun isValidJpegThumbnail(file: File): Boolean {
        if (!file.isFile || file.length() < 4L) return false
        return runCatching {
            // Robolectric and some decoders can be permissive with arbitrary bytes.
            // Require the JPEG SOI marker before asking Android to decode the image.
            val hasJpegSignature = file.inputStream().use { input ->
                input.read() == 0xFF && input.read() == 0xD8
            }
            if (!hasJpegSignature) return@runCatching false

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@runCatching false
            }

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 128 || bounds.outHeight / sampleSize > 128) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return@runCatching false
            try {
                decoded.width > 0 && decoded.height > 0
            } finally {
                decoded.recycle()
            }
        }.getOrDefault(false)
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
                val filesystemPath = resolveFilesystemPathOrNull(audioPathOrUri) ?: return null
                retriever.setDataSource(filesystemPath)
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

            if (!writeJpegThumbnail(bitmap!!, outputFile, 88)) return null
            outputFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo extraer la portada incrustada (${e.javaClass.simpleName})")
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
        val cleanPath = resolveFilesystemPathOrNull(videoPathOrUri) ?: videoPathOrUri.trim()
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
                    if (writeJpegThumbnail(finalBitmap, thumbFile, 82)) {
                        thumbPath = thumbFile.absolutePath
                    }
                } finally {
                    if (finalBitmap !== bestFallbackBitmap) {
                        finalBitmap.recycle()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaMetadataRetriever falló (${e.javaClass.simpleName})")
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
                    if (writeJpegThumbnail(fallbackBitmap, thumbFile, 82)) {
                        thumbPath = thumbFile.absolutePath
                        if (durationSeconds == 0L) {
                            durationSeconds = 1L
                        }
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
        val cleanPath = resolveFilesystemPathOrNull(mediaPathOrUri) ?: mediaPathOrUri.trim()
        val file = File(cleanPath)
        var tempInputFile: File? = null

        val inputArg = if (mediaPathOrUri.startsWith("content://", ignoreCase = true)) {
            val tempFile = runCatching {
                File.createTempFile("ffmpeg_thumb_src_", ".tmp", context.cacheDir)
            }.getOrNull() ?: return null
            val copied = runCatching {
                context.contentResolver.openInputStream(Uri.parse(mediaPathOrUri))?.use { input ->
                    tempFile.outputStream().use { output ->
                        copyInputBounded(input, output, MAX_CONTENT_URI_BYTES)
                    }
                } ?: error("No se pudo abrir el URI multimedia")
            }.getOrDefault(false) && tempFile.isFile && tempFile.length() > 0L
            if (!copied) {
                runCatching { tempFile.delete() }
                return null
            }
            tempInputFile = tempFile
            tempFile.absolutePath
        } else {
            if (!file.isFile || file.length() <= 0L) return null
            file.absolutePath
        }

        val nativeLibraryDir = context.applicationInfo.nativeLibraryDir
        val ffmpegBin = File(nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.isFile) {
            tempInputFile?.delete()
            return null
        }

        if (!thumbsDir.isDirectory && !thumbsDir.mkdirs()) {
            tempInputFile?.delete()
            return null
        }
        val thumbFile = File(thumbsDir, "thumb_${hashKey}${versionSuffix}.jpg")
        // The caller reaches this path when platform extraction failed or produced a black frame.
        // Delete stale output first so a failed FFmpeg attempt cannot be mistaken for a valid result.
        runCatching { thumbFile.delete() }

        val libraryPath = com.cdgapp.plexoh.data.engines.ytdlp.YtDlpDownloadPolicy
            .buildProcessLibraryPath(nativeLibraryDir, context.noBackupFilesDir)
            .joinToString(":")
        val baseCommand = listOf(
            ffmpegBin.absolutePath,
            "-v", "error",
            "-y",
            "-i", inputArg,
            "-map", "0:v:0",
            "-frames:v", "1",
            "-vf", "scale=512:512:force_original_aspect_ratio=decrease",
            "-q:v", "3",
            thumbFile.absolutePath
        )

        fun runExtraction(command: List<String>): Boolean {
            val logFile = runCatching {
                File.createTempFile("ffmpeg_thumb_log_", ".tmp", context.cacheDir)
            }.getOrNull() ?: return false
            var child: Process? = null
            return try {
                val processBuilder = ProcessBuilder(command)
                    .redirectErrorStream(true)
                processBuilder.environment().apply {
                    put("LD_LIBRARY_PATH", libraryPath)
                    put("TMPDIR", context.cacheDir.absolutePath)
                }
                child = processBuilder.start()
                // Drain output concurrently: redirectOutput(File) is API 26+, but Plexoh supports API 24.
                val runningChild = child
                val outputDrainer = Thread({
                    runCatching {
                        runningChild.inputStream.use { input ->
                            logFile.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                }, "ffmpeg-thumb-log").apply {
                    isDaemon = true
                    start()
                }
                // Process.waitFor(timeout, unit) and destroyForcibly() require API 26.
                // Poll exitValue instead so the app remains compatible with minSdk 24.
                fun waitForExit(process: Process, timeoutMillis: Long): Boolean {
                    val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
                    while (true) {
                        try {
                            process.exitValue()
                            return true
                        } catch (_: IllegalThreadStateException) {
                            if (System.nanoTime() >= deadline) return false
                            Thread.sleep(50L)
                        }
                    }
                }

                val completed = waitForExit(child, TimeUnit.SECONDS.toMillis(FFMPEG_ATTEMPT_TIMEOUT_SECONDS.toLong()))
                if (!completed) {
                    child.destroy()
                    if (!waitForExit(child, 2_000L)) {
                        // Android API 24 has no public force-kill Process API; request termination again
                        // and return without an unbounded wait if the native process does not exit.
                        child.destroy()
                    }
                }
                // The reader must not hold up thumbnail extraction indefinitely.
                outputDrainer.join(2_000L)
                completed && child.exitValue() == 0 && isValidJpegThumbnail(thumbFile)
            } catch (e: InterruptedException) {
                child?.destroy()
                Thread.currentThread().interrupt()
                false
            } catch (e: Exception) {
                Log.w(TAG, "Falló la ejecución FFmpeg de miniatura (${e.javaClass.simpleName})")
                child?.destroy()
                false
            } finally {
                runCatching { logFile.delete() }
            }
        }

        return try {
            // Try a representative frame first, then the first decodable frame for short clips.
            val seekCommand = baseCommand.toMutableList().apply {
                add(1, "-ss")
                add(2, "1")
            }
            val success = runExtraction(seekCommand) || runExtraction(baseCommand)
            if (success) thumbFile.absolutePath else {
                runCatching { thumbFile.delete() }
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falló el fallback FFmpeg de miniaturas (${e.javaClass.simpleName})")
            runCatching { thumbFile.delete() }
            null
        } finally {
            tempInputFile?.let { runCatching { it.delete() } }
        }
    }

    private fun resolveContentUriForFile(context: Context, pathOrUri: String): Uri? {
        val clean = resolveFilesystemPathOrNull(pathOrUri) ?: pathOrUri.trim()
        if (clean.startsWith("content://", ignoreCase = true)) return Uri.parse(clean)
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
