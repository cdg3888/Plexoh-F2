package com.cdgapp.plexoh.karaoke.data.ai

import android.content.Context
import android.os.SystemClock
import android.os.Environment
import android.util.Log
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Streams a file through SHA-256 without loading the model into memory. */
internal fun sha256Hex(file: File, shouldStop: () -> Boolean = { false }): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            if (Thread.currentThread().isInterrupted || shouldStop()) {
                throw CancellationException("Verificación SHA-256 cancelada")
            }
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString(separator = "") { byte ->
        (byte.toInt() and 0xff).toString(16).padStart(2, '0')
    }
}

@Singleton
class OnnxStemSeparatorEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ffmpegBridge: FfmpegBridge
) {
    private fun formatDurationMs(milliseconds: Long): String {
        val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
        return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    }

    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(300, TimeUnit.SECONDS)
        .build()

    private val modelDownloadMutex = Mutex()
    // Avoid running multiple memory-heavy ONNX separations concurrently on low-RAM devices.
    private val separationMutex = Mutex()

    @Volatile
    private var lastDownloadError = "Model not downloaded"

    suspend fun ensureModelDownloaded(
        profile: KaraokeQualityProfile = KaraokeQualityProfile.HIGH_QUALITY,
        shouldStop: () -> Boolean = { false },
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): File? = withContext(Dispatchers.IO) {
        modelDownloadMutex.withLock {
            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Descarga de modelo cancelada")

            val modelsDir = File(context.filesDir, "onnx_models").apply { mkdirs() }
            val modelFile = File(modelsDir, profile.modelFileName)
            if (modelFile.exists() && modelFile.length() > MIN_VALID_MODEL_BYTES) {
                val cachedSha256 = try {
                    sha256Hex(modelFile, shouldStop)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    ""
                }
                if (cachedSha256.equals(profile.expectedSha256, ignoreCase = true)) {
                    Log.i(TAG, "Modelo ONNX listo en caché y SHA-256 verificado (${modelFile.length()} bytes)")
                    return@withLock modelFile
                }
                Log.w(TAG, "El modelo ONNX en caché no coincide con el SHA-256 esperado; se descargará nuevamente")
            }
            if (modelFile.exists()) {
                Log.w(TAG, "Eliminando modelo ONNX incompleto (${modelFile.length()} bytes)")
                modelFile.delete()
            }

            val tempFile = File(modelsDir, "${profile.modelFileName}.tmp")
            val parentJob = coroutineContext[Job]
            for ((idx, url) in profile.modelUrls.withIndex()) {
                coroutineContext.ensureActive()
                if (shouldStop()) throw CancellationException("Descarga de modelo cancelada")

                onProgress(20, "Descargando modelo IA...")
                Log.i(TAG, "Descargando modelo ONNX (mirror ${idx + 1}/${profile.modelUrls.size})")
                val call = httpClient.newCall(
                    Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Android) Plexoh/1.0")
                        .build()
                )
                val cancelHandle = parentJob?.invokeOnCompletion { cause ->
                    if (cause != null) {
                        runCatching { call.cancel() }
                    }
                }
                val resOrError = try {
                    downloadModelFromCall(call, tempFile, modelFile, profile.expectedSha256, shouldStop, onProgress)
                } finally {
                    cancelHandle?.dispose()
                }

                if (resOrError == "OK" && modelFile.exists()) {
                    Log.i(TAG, "Modelo ONNX descargado correctamente (${modelFile.length()} bytes)")
                    return@withLock modelFile
                } else {
                    lastDownloadError = resOrError
                    Log.w(TAG, "Mirror ${idx + 1} falló: $resOrError")
                }
            }
            ffmpegBridge.reportDiagnosticError(
                TAG,
                "Falló la descarga del modelo ONNX: $lastDownloadError",
                RuntimeException(lastDownloadError)
            )
            null
        }
    }

    private fun downloadModelFromCall(
        call: Call,
        tempFile: File,
        modelFile: File,
        expectedSha256: String,
        shouldStop: () -> Boolean,
        onProgress: (Int, String) -> Unit
    ): String {
        return try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    "HTTP ${response.code}"
                } else {
                    val body = response.body ?: return "Empty body"
                    val contentLength = body.contentLength()
                    if (tempFile.exists()) tempFile.delete()
                    val buffer = ByteArray(64 * 1024)
                    var downloadedBytes = 0L
                    var lastNotifyMs = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            while (true) {
                                if (Thread.currentThread().isInterrupted || shouldStop()) {
                                    call.cancel()
                                    throw CancellationException("Descarga de modelo cancelada")
                                }
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read
                                val now = System.currentTimeMillis()
                                if (now - lastNotifyMs >= 600L) {
                                    lastNotifyMs = now
                                    if (contentLength > 0L) {
                                        val dlPct = ((downloadedBytes * 100L) / contentLength).toInt().coerceIn(0, 100)
                                        val overallPct = 20 + (dlPct * 3 / 100)
                                        onProgress(overallPct, "Descargando modelo IA ($dlPct%)")
                                    } else {
                                        val mb = downloadedBytes / (1024 * 1024)
                                        onProgress(21, "Descargando modelo IA (${mb} MB)...")
                                    }
                                }
                            }
                        }
                    }
                    val sizeMatches = contentLength <= 0L || downloadedBytes == contentLength
                    if (sizeMatches && tempFile.exists() && tempFile.length() > MIN_VALID_MODEL_BYTES) {
                        val actualSha256 = sha256Hex(tempFile, shouldStop)
                        if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                            tempFile.delete()
                            return "sha256 mismatch"
                        }
                        if (tempFile.renameTo(modelFile)) {
                            "OK"
                        } else {
                            tempFile.copyTo(modelFile, overwrite = true)
                            tempFile.delete()
                            "OK"
                        }
                    } else {
                        val len = tempFile.length()
                        tempFile.delete()
                        if (!sizeMatches) "incomplete=$downloadedBytes/$contentLength" else "size=$len"
                    }
                }
            }
        } catch (ce: CancellationException) {
            call.cancel()
            runCatching { tempFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            if (shouldStop()) {
                throw CancellationException("Descarga de modelo cancelada").apply { initCause(t) }
            }
            t.message ?: t.javaClass.simpleName
        }
    }

    suspend fun separateStems(
        inputFilePath: String,
        outputInstrumentalFile: File,
        exportFormat: String,
        shouldStop: () -> Boolean = { false },
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): FfmpegExecResult = withContext(Dispatchers.IO) {
        separationMutex.withLock {
        val uniqueSuffix = "${System.currentTimeMillis()}_${Thread.currentThread().id}"
        val tempWav = File(ffmpegBridge.getCacheDir(), "stem_input_$uniqueSuffix.wav")
        val tempInstrumentalWav = File(ffmpegBridge.getCacheDir(), "stem_inst_$uniqueSuffix.wav")

        try {
            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")

            onProgress(10, "Preparando audio...")
            val convertCmd = listOf(
                "-y", "-i", inputFilePath,
                "-ar", "44100", "-ac", "2", "-sample_fmt", "s16",
                tempWav.absolutePath
            )
            val convertRes = ffmpegBridge.executeCommand(convertCmd)
            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")
            if (!convertRes.success || !tempWav.exists()) {
                return@withContext convertRes
            }

            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")

            var aiSuccess = false

            val profile = KaraokeQualityProfile.selectedOrRecommended(context)
            onProgress(20, "Verificando modelo IA (${profile.name})...")
            val modelFile = ensureModelDownloaded(
                profile = profile,
                shouldStop = shouldStop,
                onProgress = onProgress
            )
            if (modelFile != null && modelFile.exists()) {
                try {
                    onProgress(24, "Cargando modelo IA...")
                    val t0 = System.currentTimeMillis()
                    val env = OrtEnvironment.getEnvironment()
                    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                    val memoryInfo = android.app.ActivityManager.MemoryInfo()
                    activityManager?.getMemoryInfo(memoryInfo)
                    val lowRamDevice = activityManager?.isLowRamDevice == true
                    val availableMemoryMiB = memoryInfo.availMem / (1024L * 1024L)
                    val totalMemoryMiB = memoryInfo.totalMem / (1024L * 1024L)
                    val xnnpackThreads = recommendedXnnpackThreads(totalMemoryMiB, availableMemoryMiB, lowRamDevice)
                    val ortIntraOpThreads = 1
                    // ALL_OPT fue medido casi 1,92x más lento en el SM-A750G; mantener BASIC_OPT.
                    val graphOptimization = OrtSession.SessionOptions.OptLevel.BASIC_OPT
                    Log.i(TAG, "Configuración ONNX: ORTIntraOpThreads=$ortIntraOpThreads, " +
                        "XNNPACKThreads=$xnnpackThreads, interOpThreads=1, " +
                        "núcleos=${Runtime.getRuntime().availableProcessors()}, lowRam=$lowRamDevice, " +
                        "memoriaSistemaLibreMiB=$availableMemoryMiB, memoriaSistemaTotalMiB=$totalMemoryMiB, " +
                        "optimización=$graphOptimization, executionMode=SEQUENTIAL")
                    val sessionOptions = OrtSession.SessionOptions().apply {
                        setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
                        setIntraOpNumThreads(ortIntraOpThreads)
                        setInterOpNumThreads(1)
                        addConfigEntry("session.intra_op.allow_spinning", "0")
                        setMemoryPatternOptimization(true)
                        setCPUArenaAllocator(true)
                        setOptimizationLevel(graphOptimization)
                        addXnnpack(mapOf("intra_op_num_threads" to xnnpackThreads.toString()))
                    }
                    try {
                        val session = env.createSession(modelFile.absolutePath, sessionOptions)
                        Log.i(TAG, "Sesión ONNX creada en ${System.currentTimeMillis() - t0} ms")
                        try {
                            val processingStartedAt = SystemClock.elapsedRealtime()
                            // Keep diagnostics outside cacheDir: cache files may be deleted by Android.
                            // The worker publishes this report to Download/Plexoh/Diagnosticos.
                            val diagnosticDirectory = File(
                                context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                                    ?: context.filesDir,
                                "Plexoh/Diagnosticos"
                            ).apply { mkdirs() }
                            val diagnosticFile = File(diagnosticDirectory, "diagnostico_karaoke.txt")
                            runCatching { diagnosticFile.delete() }
                            onProgress(25, "Separando voces con IA...")
                            val inputTensorInfo = session.inputInfo.values.firstOrNull()?.info as? TensorInfo
                                ?: error("El modelo no expone un tensor de entrada válido")
                            val outputTensorInfo = session.outputInfo.values.firstOrNull()?.info as? TensorInfo
                                ?: error("El modelo no expone un tensor de salida válido")
                            val inputShape = inputTensorInfo.shape
                            val outputShape = outputTensorInfo.shape
                            require(
                                inputShape.size == 4 &&
                                    (inputShape[0] == -1L || inputShape[0] == 1L) &&
                                    inputShape[1] == 4L &&
                                    inputShape[2] > 0L &&
                                    inputShape[3] > 0L
                            ) {
                                "Forma de entrada MDX incompatible: ${inputShape.contentToString()}"
                            }
                            val modelDimF = inputShape[2].toInt()
                            val modelDimT = inputShape[3].toInt()
                            val metadata = session.metadata.customMetadata
                            val metadataNfft = metadata.entries.firstOrNull {
                                it.key.equals("n_fft", true) || it.key.equals("nfft", true)
                            }?.value?.toIntOrNull()
                            val metadataHop = metadata.entries.firstOrNull {
                                it.key.equals("hop_length", true) || it.key.equals("hop", true)
                            }?.value?.toIntOrNull()
                            val compensate = metadata.entries.firstOrNull {
                                it.key.equals("compensate", true)
                            }?.value?.toFloatOrNull() ?: 1.0f
                            val modelNfft = metadataNfft ?: profile.nFft
                            val modelHopLength = metadataHop ?: profile.hopLength
                            require(modelNfft == modelDimF * 2) {
                                "n_fft=$modelNfft no coincide con dim_f=$modelDimF"
                            }
                            require(modelDimF == profile.dimF && modelDimT == profile.dimT) {
                                "El modelo descargado no coincide con el perfil ${profile.name}: " +
                                    "dim_f=$modelDimF dim_t=$modelDimT"
                            }
                            require(
                                outputShape.size == 4 &&
                                    (outputShape[0] == -1L || outputShape[0] == 1L) &&
                                    outputShape[1] == 4L &&
                                    outputShape[2] == modelDimF.toLong() &&
                                    outputShape[3] == modelDimT.toLong()
                            ) {
                                "Forma de salida MDX incompatible: ${outputShape.contentToString()}"
                            }
                            Log.i(TAG, "Modelo validado: perfil=${profile.name}, archivo=${profile.modelFileName}, " +
                                "n_fft=$modelNfft hop_length=$modelHopLength dim_f=$modelDimF dim_t=$modelDimT " +
                                "overlap=${profile.overlapRatio} compensate=$compensate metadatos=${metadata.keys}")
                            val processor = MdxNetAudioProcessor(
                                session = session,
                                env = env,
                                shouldStop = shouldStop,
                                diagnosticFile = diagnosticFile,
                                nFft = modelNfft,
                                hopLength = modelHopLength,
                                dimF = modelDimF,
                                dimT = modelDimT,
                                overlapRatio = profile.overlapRatio,
                                diagnosticInfo = "KaraokeProfile=${profile.name}\n" +
                                    "KaraokeModel=${profile.modelFileName}\n" +
                                    "KaraokeOverlapRatio=${profile.overlapRatio}\n" +
                                    "KaraokeCompensateMetadata=$compensate\n" +
                                    "ONNXIntraOpThreads=$ortIntraOpThreads\n" +
                                    "ONNXXnnpackThreads=$xnnpackThreads\n" +
                                    "ONNXExecutionMode=SEQUENTIAL\n" +
                                    "ONNXMemoryPatternOptimization=true\n" +
                                    "ONNXCPUMemoryArena=true\n" +
                                    "ONNXGraphOptimization=$graphOptimization\n" +
                                    "ONNXLowRamDevice=$lowRamDevice\n" +
                                    "ONNXSystemAvailableMemoryMiB=$availableMemoryMiB\n" +
                                    "ONNXSystemTotalMemoryMiB=$totalMemoryMiB\n",
                                onProgress = { fraction ->
                                    val pct = (25 + (fraction * 60f)).toInt().coerceIn(25, 85)
                                    val elapsedMs = SystemClock.elapsedRealtime() - processingStartedAt
                                    val etaMs = if (fraction > 0.01f) {
                                        (elapsedMs * (1.0f - fraction) / fraction).toLong().coerceAtLeast(0L)
                                    } else {
                                        -1L
                                    }
                                    val elapsedText = formatDurationMs(elapsedMs)
                                    val etaText = if (etaMs >= 0L) formatDurationMs(etaMs) else "calculando"
                                    onProgress(
                                        pct,
                                        "Separando IA ($pct%) · transcurrido $elapsedText · restante aprox. $etaText"
                                    )
                                }
                            )
                            processor.processWav(tempWav, tempInstrumentalWav)
                            if (tempInstrumentalWav.exists() && tempInstrumentalWav.length() > 0L) {
                                aiSuccess = true
                            } else {
                            }
                        } finally {
                            runCatching { session.close() }
                        }
                    } finally {
                        runCatching { sessionOptions.close() }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (oom: OutOfMemoryError) {
                    // Do not start the heavier FFmpeg fallback after the process has exhausted memory.
                    Log.e(TAG, "Memoria insuficiente durante separación ONNX; se aborta sin fallback")
                    throw oom
                } catch (t: Throwable) {
                    if (t is CancellationException || t.cause is CancellationException || shouldStop()) {
                        throw CancellationException("Proceso ONNX cancelado").apply { initCause(t) }
                    }
                    ffmpegBridge.reportDiagnosticError(TAG, "Error ejecutando ONNX Runtime; no se usará FFmpeg como sustituto del stem (${t.javaClass.simpleName})", null)
                    return@withContext FfmpegExecResult(
                        success = false,
                        output = "Falló la separación de stems con IA: ${sanitizeKaraokeDiagnosticText(t.message ?: t.javaClass.simpleName)}"
                    )
                }
            } else {
                return@withContext FfmpegExecResult(
                    success = false,
                    output = "No se pudo obtener el modelo ONNX: $lastDownloadError"
                )
            }

            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")

            if (!aiSuccess) {
                return@withContext FfmpegExecResult(
                    success = false,
                    output = "La separación ONNX no generó un stem instrumental válido; no se ejecutará el fallback FFmpeg."
                )
            }
            val finalExecutionResult = FfmpegExecResult(success = true, output = "ONNX-AI")

            if (!tempInstrumentalWav.exists() || tempInstrumentalWav.length() == 0L) {
                return@withContext FfmpegExecResult(success = false, output = "Instrumental wav creation failed")
            }

            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")

            onProgress(88, "Exportando ${exportFormat.uppercase()}...")
            val exportCmd = when (exportFormat.lowercase()) {
                "flac" -> listOf(
                    "-y", "-i", tempInstrumentalWav.absolutePath,
                    "-c:a", "flac", outputInstrumentalFile.absolutePath
                )
                "mp3" -> listOf(
                    "-y", "-i", tempInstrumentalWav.absolutePath,
                    "-c:a", "libmp3lame", "-b:a", "320k", outputInstrumentalFile.absolutePath
                )
                else -> listOf(
                    "-y", "-i", tempInstrumentalWav.absolutePath,
                    "-c:a", "copy", outputInstrumentalFile.absolutePath
                )
            }

            val exportRes = ffmpegBridge.executeCommand(exportCmd)
            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")
            if (exportRes.success) {
                FfmpegExecResult(success = true, output = finalExecutionResult.output)
            } else {
                exportRes
            }
        } finally {
            runCatching { tempWav.delete() }
            runCatching { tempInstrumentalWav.delete() }
        }
        }
    }

    suspend fun createKaraokeVideo(
        videoInputPath: String,
        instrumentalAudioPath: String,
        outputVideoFile: File,
        shouldStop: () -> Boolean = { false }
    ): FfmpegExecResult = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        if (shouldStop()) throw CancellationException("Proceso cancelado")
        val cmd = listOf(
            "-y",
            "-i", videoInputPath,
            "-i", instrumentalAudioPath,
            "-c:v", "copy",
            "-map", "0:v:0",
            "-map", "1:a:0",
            "-shortest",
            outputVideoFile.absolutePath
        )
        val res = ffmpegBridge.executeCommand(cmd)
        coroutineContext.ensureActive()
        if (shouldStop()) throw CancellationException("Proceso cancelado")
        res
    }

    private fun recommendedXnnpackThreads(
        totalMemoryMiB: Long,
        availableMemoryMiB: Long,
        lowRamDevice: Boolean
    ): Int {
        // XNNPACK owns its own thread pool; two workers are conservative on low-memory phones.
        // This setting does not pin workers to the Cortex-A73 cores.
        val lowEndDevice = lowRamDevice ||
            totalMemoryMiB <= MAX_LOW_END_MEMORY_MIB ||
            availableMemoryMiB < MIN_FREE_MEMORY_FOR_TWO_XNNPACK_THREADS
        if (lowEndDevice) return 2
        return Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
    }

    companion object {
        private const val TAG = "KaraokeONNX"
        private const val MAX_LOW_END_MEMORY_MIB = 4_096L
        private const val MIN_FREE_MEMORY_FOR_TWO_XNNPACK_THREADS = 800L
        private const val MIN_VALID_MODEL_BYTES = 20_000_000L
    }
}
