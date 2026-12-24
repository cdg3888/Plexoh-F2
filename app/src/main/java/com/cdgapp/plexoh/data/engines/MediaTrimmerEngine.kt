package com.cdgapp.plexoh.data.engines

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.cdgapp.plexoh.data.diagnostics.DiagnosticLogger
import com.cdgapp.plexoh.data.engines.ytdlp.YtDlpDownloadPolicy
import com.cdgapp.plexoh.data.engines.ytdlp.YtDlpEngineInitializer
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.domain.contracts.LibraryRepository
import com.cdgapp.plexoh.domain.model.AudioTrimEnginePreference
import com.cdgapp.plexoh.domain.model.LibraryItem
import com.cdgapp.plexoh.domain.model.MediaCategory
import com.cdgapp.plexoh.domain.model.TrimEngineUsed
import com.cdgapp.plexoh.domain.model.TrimMediaRequest
import com.cdgapp.plexoh.domain.model.TrimMediaResult
import com.cdgapp.plexoh.domain.model.VideoTrimEnginePreference
import com.yausername.youtubedl_android.YoutubeDL
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

@Singleton
@OptIn(UnstableApi::class)
class MediaTrimmerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: PlexohPreferences,
    private val diagnosticLogger: DiagnosticLogger,
    private val ytDlpInitializer: YtDlpEngineInitializer,
    private val libraryRepository: LibraryRepository
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun trimMedia(
        request: TrimMediaRequest,
        onProgress: (progress: Float, activeEngineLabel: String) -> Unit
    ): Result<TrimMediaResult> = withContext(Dispatchers.IO) {
        val rawPath = request.sourceItem.filePath.trim()
        if (rawPath.isBlank() ||
            rawPath.startsWith("http://", ignoreCase = true) ||
            rawPath.startsWith("https://", ignoreCase = true)
        ) {
            val err =
                IllegalArgumentException("Solo se pueden recortar archivos locales descargados.")
            diagnosticLogger.log(TAG, "Recorte rechazado: origen remoto o ruta vacía (ruta omitida por privacidad)", err)
            return@withContext Result.failure(err)
        }

        val startMs = request.startMs.coerceAtLeast(0L)
        val endMs = request.endMs.coerceAtLeast(startMs + MIN_CLIP_DURATION_MS)
        val isAudioSource = isAudioItem(request.sourceItem)
        val effectiveExtractAudio = request.extractAudioOnly && !isAudioSource
        val settings = preferences.state.value

        val (primaryEngine, secondaryEngine) = resolveEngineChain(
            isAudioSource = isAudioSource,
            extractAudioOnly = effectiveExtractAudio,
            audioPref = settings.audioTrimEngine,
            videoPref = settings.videoTrimEngine,
            autoFallback = settings.trimAutoFallbackEnabled
        )

        diagnosticLogger.log(
            TAG,
            "Inicio recorte: titulo='${request.sourceItem.title}', tipo=${if (isAudioSource) "AUDIO" else "VIDEO"}, " +
                "inicio=${formatTimestampForLog(startMs)}, fin=${formatTimestampForLog(endMs)}, " +
                "duracion=${endMs - startMs}ms, extraerAudio=$effectiveExtractAudio, reemplazar=${request.replaceOriginal}, " +
                "primario=${primaryEngine.label}, secundario=${secondaryEngine?.label ?: "Ninguno"}, " +
                "fallbackAuto=${settings.trimAutoFallbackEnabled}"
        )

        val tempDir = File(context.cacheDir, "media_trimmer").apply { mkdirs() }
        var stagedInputFile: File? = null
        var outputTempFile: File? = null

        try {
            val sourceExt = resolveSourceExtension(request.sourceItem)
            val resolvedAudioExtractExt = if (effectiveExtractAudio) {
                detectNativeAudioExtension(rawPath, sourceExt)
            } else {
                sourceExt
            }

            suspend fun runEngine(engine: TrimEngineUsed): Pair<File, String> {
                onProgress(0.02f, engine.label)
                return when (engine) {
                    TrimEngineUsed.FFMPEG -> {
                        val localInputPath = if (rawPath.startsWith("content://", ignoreCase = true)) {
                            stagedInputFile?.takeIf { it.isFile && it.length() > 0L }?.absolutePath
                                ?: stageContentUriToTempFile(rawPath, sourceExt, tempDir).also {
                                    stagedInputFile = it
                                }.absolutePath
                        } else {
                            val direct = File(rawPath.removePrefix("file://"))
                            require(direct.isFile && direct.length() > 0L) {
                                "No se encontró el archivo local para recortar"
                            }
                            direct.absolutePath
                        }

                        val targetExt = if (effectiveExtractAudio) {
                            resolvedAudioExtractExt
                        } else {
                            sourceExt.ifBlank { if (isAudioSource) "m4a" else "mp4" }
                        }
                        val outFile = File(tempDir, "trim_ffmpeg_${UUID.randomUUID()}.$targetExt")
                        outputTempFile = outFile
                        diagnosticLogger.log(
                            TAG,
                            "Ejecutando ${engine.label} (entrada='$sourceExt', salida='.$targetExt', extraerAudio=$effectiveExtractAudio)"
                        )
                        executeFfmpegTrim(
                            inputPath = localInputPath,
                            outputFile = outFile,
                            startMs = startMs,
                            endMs = endMs,
                            extractAudioOnly = effectiveExtractAudio,
                            outputExt = targetExt,
                            onProgress = { pct -> onProgress((pct * 0.90f).coerceIn(0.02f, 0.90f), engine.label) }
                        )
                        outFile to targetExt
                    }

                    TrimEngineUsed.MEDIA3 -> {
                        val targetExt = if (isAudioSource || effectiveExtractAudio) "m4a" else "mp4"
                        val outFile = File(tempDir, "trim_media3_${UUID.randomUUID()}.$targetExt")
                        outputTempFile = outFile
                        val sourceUri = if (rawPath.startsWith("content://", ignoreCase = true) ||
                            rawPath.startsWith("file://", ignoreCase = true)
                        ) {
                            Uri.parse(rawPath)
                        } else {
                            Uri.fromFile(File(rawPath))
                        }
                        diagnosticLogger.log(
                            TAG,
                            "Ejecutando ${engine.label} (salida='.$targetExt', removeVideo=$effectiveExtractAudio)"
                        )
                        executeMedia3Trim(
                            inputUri = sourceUri,
                            outputFile = outFile,
                            startMs = startMs,
                            endMs = endMs,
                            removeVideo = effectiveExtractAudio,
                            onProgress = { pct -> onProgress((pct * 0.90f).coerceIn(0.02f, 0.90f), engine.label) }
                        )
                        outFile to targetExt
                    }
                }
            }

            var usedEngine = primaryEngine
            var usedFallback = false
            var fallbackWarning: String? = null

            val (producedFile, producedExt) = try {
                runEngine(primaryEngine)
            } catch (ce: CancellationException) {
                diagnosticLogger.log(TAG, "Recorte cancelado por el usuario durante ${primaryEngine.label}")
                throw ce
            } catch (primaryError: Exception) {
                runCatching { outputTempFile?.delete() }
                outputTempFile = null
                if (secondaryEngine != null) {
                    val warning = "Falló ${primaryEngine.label} (${primaryError.message ?: "error"}). " +
                        "Reintentando con ${secondaryEngine.label}."
                    diagnosticLogger.log(TAG, "ADVERTENCIA: $warning", primaryError)
                    fallbackWarning = warning
                    usedFallback = true
                    usedEngine = secondaryEngine
                    onProgress(0.05f, "${secondaryEngine.label} (Fallback)")
                    try {
                        runEngine(secondaryEngine)
                    } catch (ce: CancellationException) {
                        diagnosticLogger.log(TAG, "Recorte cancelado por el usuario durante fallback ${secondaryEngine.label}")
                        throw ce
                    } catch (secondaryError: Exception) {
                        secondaryError.addSuppressed(primaryError)
                        diagnosticLogger.log(
                            TAG,
                            "Error definitivo tras fallback ${secondaryEngine.label}",
                            secondaryError
                        )
                        throw secondaryError
                    }
                } else {
                    diagnosticLogger.log(
                        TAG,
                        "Error en ${primaryEngine.label} sin fallback disponible",
                        primaryError
                    )
                    throw primaryError
                }
            }

            currentCoroutineContext().ensureActive()
            onProgress(0.94f, "Guardando en Biblioteca...")

            val committed = libraryRepository.commitTrimmedMedia(
                sourceItem = request.sourceItem,
                trimmedTempFile = producedFile,
                outputTitle = request.outputName,
                outputExtension = producedExt,
                extractAudioOnly = effectiveExtractAudio,
                replaceOriginal = request.replaceOriginal
            ).getOrThrow()

            onProgress(1f, usedEngine.label)
            diagnosticLogger.log(
                TAG,
                "Recorte completado con ${usedEngine.label}: id='${committed.id}', titulo='${committed.title}', " +
                    "categoria=${committed.category}, duracion=${committed.durationSeconds}s, " +
                    "peso=${committed.sizeLabel}, calidad=${committed.resolutionOrCodec}, fallback=$usedFallback"
            )

            Result.success(
                TrimMediaResult(
                    updatedItem = committed,
                    engineUsed = usedEngine,
                    usedFallback = usedFallback,
                    fallbackWarning = fallbackWarning
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Exception) {
            diagnosticLogger.log(TAG, "Falló el proceso de recorte", error)
            Result.failure(error)
        } finally {
            runCatching { stagedInputFile?.delete() }
            runCatching { outputTempFile?.delete() }
        }
    }

    private fun resolveEngineChain(
        isAudioSource: Boolean,
        extractAudioOnly: Boolean,
        audioPref: AudioTrimEnginePreference,
        videoPref: VideoTrimEnginePreference,
        autoFallback: Boolean
    ): Pair<TrimEngineUsed, TrimEngineUsed?> {
        if (extractAudioOnly) {
            val secondary = if (autoFallback) TrimEngineUsed.MEDIA3 else null
            return TrimEngineUsed.FFMPEG to secondary
        }
        return if (isAudioSource) {
            when (audioPref) {
                AudioTrimEnginePreference.AUTO ->
                    TrimEngineUsed.FFMPEG to (if (autoFallback) TrimEngineUsed.MEDIA3 else null)
                AudioTrimEnginePreference.FFMPEG_ONLY -> TrimEngineUsed.FFMPEG to null
                AudioTrimEnginePreference.MEDIA3_ONLY -> TrimEngineUsed.MEDIA3 to null
            }
        } else {
            when (videoPref) {
                VideoTrimEnginePreference.AUTO ->
                    TrimEngineUsed.MEDIA3 to (if (autoFallback) TrimEngineUsed.FFMPEG else null)
                VideoTrimEnginePreference.MEDIA3_ONLY -> TrimEngineUsed.MEDIA3 to null
                VideoTrimEnginePreference.FFMPEG_ONLY -> TrimEngineUsed.FFMPEG to null
            }
        }
    }

    private suspend fun executeFfmpegTrim(
        inputPath: String,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        extractAudioOnly: Boolean,
        outputExt: String,
        onProgress: (Float) -> Unit
    ) {
        ytDlpInitializer.ensureInitialized(triggerBackgroundUpdate = false)
        val nativeLibraryDir = context.applicationInfo.nativeLibraryDir
        val ffmpegBin = File(nativeLibraryDir, "libffmpeg.so")
        check(ffmpegBin.isFile) { "No se encontró el binario libffmpeg.so en $nativeLibraryDir" }

        val clipDurationMs = (endMs - startMs).coerceAtLeast(MIN_CLIP_DURATION_MS)
        val clipDurationSeconds = clipDurationMs / 1000.0
        val startArg = formatFfmpegTime(startMs)
        val durationArg = formatFfmpegTime(clipDurationMs)

        val isFlacOutput = outputExt.equals("flac", ignoreCase = true)
        val command = buildList {
            add(ffmpegBin.absolutePath)
            add("-y")
            add("-ss")
            add(startArg)
            add("-i")
            add(inputPath)
            add("-t")
            add(durationArg)
            if (isFlacOutput) {
                add("-vn")
                add("-c:a")
                add("flac")
                add("-compression_level")
                add("5")
            } else if (extractAudioOnly) {
                add("-vn")
                add("-c:a")
                add("copy")
            } else {
                add("-c")
                add("copy")
                add("-avoid_negative_ts")
                add("make_zero")
            }
            if (outputExt.equals("mp4", ignoreCase = true) || outputExt.equals("m4a", ignoreCase = true)) {
                add("-movflags")
                add("+faststart")
            }
            add(outputFile.absolutePath)
        }

        val pb = ProcessBuilder(command).redirectErrorStream(true)
        pb.environment().apply {
            put(
                "LD_LIBRARY_PATH",
                YtDlpDownloadPolicy.buildProcessLibraryPath(nativeLibraryDir, context.noBackupFilesDir)
                    .joinToString(":")
            )
            put("TMPDIR", context.cacheDir.absolutePath)
            put("HOME", File(context.noBackupFilesDir, "${YoutubeDL.baseName}/packages/python/usr").absolutePath)
        }

        suspendCancellableCoroutine<Unit> { continuation ->
            val process = try {
                pb.start()
            } catch (startError: Exception) {
                continuation.resumeWithException(startError)
                return@suspendCancellableCoroutine
            }

            continuation.invokeOnCancellation {
                runCatching { process.destroy() }
                runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && process.isAlive) {
                        process.destroyForcibly()
                    }
                }
            }

            val logsBuilder = StringBuilder()
            try {
                process.inputStream.bufferedReader().use { reader ->
                    var line = reader.readLine()
                    while (line != null && continuation.isActive) {
                        logsBuilder.appendLine(line)
                        if (logsBuilder.length > MAX_FFMPEG_LOG_CHARS) {
                            logsBuilder.delete(0, logsBuilder.length - MAX_FFMPEG_LOG_CHARS)
                        }
                        if (clipDurationSeconds > 0.0) {
                            FFMPEG_FRACTIONAL_TIME_REGEX.find(line)?.let { match ->
                                val h = match.groupValues[1].toDoubleOrNull() ?: 0.0
                                val m = match.groupValues[2].toDoubleOrNull() ?: 0.0
                                val s = match.groupValues[3].toDoubleOrNull() ?: 0.0
                                val processedSec = h * 3600.0 + m * 60.0 + s
                                onProgress((processedSec / clipDurationSeconds).toFloat().coerceIn(0.02f, 0.99f))
                            }
                        }
                        line = reader.readLine()
                    }
                }
                val exitCode = process.waitFor()
                if (!continuation.isActive) return@suspendCancellableCoroutine
                if (exitCode != 0 || !outputFile.isFile || outputFile.length() <= 0L) {
                    val tail = logsBuilder.toString().takeLast(1_600)
                    continuation.resumeWithException(
                        IllegalStateException("FFmpeg finalizó con código $exitCode: $tail")
                    )
                } else {
                    continuation.resume(Unit)
                }
            } catch (ioError: Exception) {
                // A progress callback or stream read can fail while FFmpeg is still
                // running. Do not leave a native process behind after the coroutine fails.
                runCatching { process.destroy() }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    runCatching {
                        if (process.isAlive) process.destroyForcibly()
                    }
                }
                if (continuation.isActive) {
                    continuation.resumeWithException(ioError)
                }
            }
        }
    }

    private suspend fun executeMedia3Trim(
        inputUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        removeVideo: Boolean,
        onProgress: (Float) -> Unit
    ) {
        withContext(Dispatchers.Main) {
            val mediaItem = MediaItem.Builder()
                .setUri(inputUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build()
                )
                .build()

            val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                .setRemoveVideo(removeVideo)
                .build()

            val completedFlag = AtomicBoolean(false)
            var transformerRef: Transformer? = null

            val progressJob = launch {
                val progressHolder = ProgressHolder()
                while (isActive && !completedFlag.get()) {
                    val t = transformerRef
                    if (t != null) {
                        val state = runCatching { t.getProgress(progressHolder) }
                            .getOrDefault(Transformer.PROGRESS_STATE_NOT_STARTED)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((progressHolder.progress / 100f).coerceIn(0.02f, 0.99f))
                        }
                    }
                    delay(200L)
                }
            }

            try {
                suspendCancellableCoroutine<Unit> { continuation ->
                    val listener = object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            completedFlag.set(true)
                            if (continuation.isActive) {
                                if (outputFile.isFile && outputFile.length() > 0L) {
                                    continuation.resume(Unit)
                                } else {
                                    continuation.resumeWithException(
                                        IllegalStateException("Media3 Transformer no generó archivo de salida válido.")
                                    )
                                }
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            completedFlag.set(true)
                            if (continuation.isActive) {
                                continuation.resumeWithException(exportException)
                            }
                        }
                    }

                    val transformer = Transformer.Builder(context)
                        .addListener(listener)
                        .build()
                    transformerRef = transformer

                    continuation.invokeOnCancellation {
                        completedFlag.set(true)
                        mainHandler.post { runCatching { transformer.cancel() } }
                    }

                    transformer.start(editedMediaItem, outputFile.absolutePath)
                }
            } finally {
                completedFlag.set(true)
                progressJob.cancel()
            }
        }
    }

    private suspend fun stageContentUriToTempFile(rawUri: String, ext: String, tempDir: File): File {
        val safeExt = ext.ifBlank { "tmp" }
        val staged = File(tempDir, "stage_in_${UUID.randomUUID()}.$safeExt")
        try {
            val uri = Uri.parse(rawUri)
            val input = context.contentResolver.openInputStream(uri)
                ?: error("No se pudo abrir el archivo desde ContentResolver para FFmpeg")
            input.use { src ->
                staged.outputStream().use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = src.read(buffer)
                        if (read == -1) break
                        if (read > 0) dst.write(buffer, 0, read)
                    }
                    dst.fd.sync()
                }
            }
            check(staged.isFile && staged.length() > 0L) {
                "La copia temporal de entrada está vacía"
            }
            return staged
        } catch (error: Throwable) {
            runCatching { staged.delete() }
            throw error
        }
    }

    private fun detectNativeAudioExtension(rawPath: String, sourceExt: String): String {
        val extractor = MediaExtractor()
        try {
            if (rawPath.startsWith("content://", ignoreCase = true)) {
                extractor.setDataSource(context, Uri.parse(rawPath), null)
            } else {
                extractor.setDataSource(rawPath.removePrefix("file://"))
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US).orEmpty()
                if (!mime.startsWith("audio/")) continue
                return when {
                    mime.contains("flac") -> "flac"
                    mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
                    mime.contains("opus") -> "opus"
                    mime.contains("vorbis") -> "ogg"
                    mime.contains("raw") || mime.contains("pcm") -> "wav"
                    mime.contains("mp4a") || mime.contains("aac") -> "m4a"
                    else -> "m4a"
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
        }
        return when (sourceExt.lowercase(Locale.US)) {
            "webm" -> "opus"
            "ogg" -> "ogg"
            else -> "m4a"
        }
    }

    private fun resolveSourceExtension(item: LibraryItem): String {
        val path = item.filePath.trim()
        if (path.startsWith("content://", ignoreCase = true)) {
            val displayName = runCatching {
                context.contentResolver.query(
                    Uri.parse(path),
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                }
            }.getOrNull()
            val fromName = displayName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
            if (fromName.isNotBlank() && fromName.length <= 6) return fromName

            val mime = runCatching { context.contentResolver.getType(Uri.parse(path)) }.getOrNull().orEmpty()
            mimeToExtension(mime)?.let { return it }
        } else {
            val cleanName = path.substringBefore('?').substringBefore('#')
            val fromPath = cleanName.substringAfterLast('.', "").lowercase(Locale.US)
            if (fromPath.isNotBlank() && fromPath.length <= 6) return fromPath
        }

        val codecUpper = item.resolutionOrCodec.trim().uppercase(Locale.US)
        return when {
            codecUpper.contains("FLAC") -> "flac"
            codecUpper.contains("WAV") -> "wav"
            codecUpper.contains("MP3") -> "mp3"
            codecUpper.contains("OPUS") -> "opus"
            codecUpper.contains("OGG") -> "ogg"
            codecUpper.contains("M4A") || codecUpper.contains("AAC") -> "m4a"
            codecUpper.contains("MKV") -> "mkv"
            codecUpper.contains("WEBM") -> "webm"
            item.category == MediaCategory.AUDIO -> "m4a"
            else -> "mp4"
        }
    }

    private fun mimeToExtension(mime: String): String? = when (mime.lowercase(Locale.US)) {
        "video/mp4" -> "mp4"
        "video/x-matroska" -> "mkv"
        "video/webm" -> "webm"
        "audio/flac" -> "flac"
        "audio/mpeg" -> "mp3"
        "audio/mp4", "audio/aac" -> "m4a"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/ogg", "audio/opus" -> "ogg"
        else -> null
    }

    private fun isAudioItem(item: LibraryItem): Boolean {
        if (item.category == MediaCategory.AUDIO) return true
        val ext = resolveSourceExtension(item)
        return ext in AUDIO_EXTENSIONS
    }

    private fun formatFfmpegTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    }

    private fun formatTimestampForLog(ms: Long): String = formatFfmpegTime(ms)

    companion object {
        private const val TAG = "MediaTrimmer"
        private const val MIN_CLIP_DURATION_MS = 500L
        private const val MAX_FFMPEG_LOG_CHARS = 24_000
        private val FFMPEG_FRACTIONAL_TIME_REGEX = Regex("""time=(\d{2}):(\d{2}):(\d{2}(?:\.\d+)?)""")
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "weba")
    }
}
