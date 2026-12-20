package com.cdgapp.plexoh.karaoke.data.ai

import android.content.Context
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class OnnxStemSeparatorEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ffmpegBridge: FfmpegBridge
) {
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(300, TimeUnit.SECONDS)
        .build()

    private val modelUrls = listOf(
        "https://huggingface.co/seanghay/uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx?download=true",
        "https://huggingface.co/Blane187/all_public_uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx?download=true",
        "https://huggingface.co/k2-fsa/sherpa-onnx-models/resolve/main/source-separation-models/UVR-MDX-NET-Inst_HQ_3.onnx?download=true"
    )

    private val modelDownloadMutex = Mutex()

    @Volatile
    private var lastDownloadError = "Model not downloaded"

    suspend fun ensureModelDownloaded(
        shouldStop: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.IO) {
        modelDownloadMutex.withLock {
            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Descarga de modelo cancelada")

            val modelsDir = File(context.filesDir, "onnx_models").apply { mkdirs() }
            val modelFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx")
            if (modelFile.exists() && modelFile.length() > 20_000_000L) {
                return@withLock modelFile
            }
            if (modelFile.exists()) modelFile.delete()

            val tempFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx.tmp")
            for (url in modelUrls) {
                coroutineContext.ensureActive()
                if (shouldStop()) throw CancellationException("Descarga de modelo cancelada")

                val call = httpClient.newCall(
                    Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Android) Plexoh/1.0")
                        .build()
                )
                val resOrError = try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            "HTTP ${response.code}"
                        } else {
                            val body = response.body
                            if (body == null) {
                                "Empty body"
                            } else {
                                if (tempFile.exists()) tempFile.delete()
                                val buffer = ByteArray(64 * 1024)
                                body.byteStream().use { input ->
                                    FileOutputStream(tempFile).use { output ->
                                        while (true) {
                                            coroutineContext.ensureActive()
                                            if (shouldStop()) {
                                                call.cancel()
                                                throw CancellationException("Descarga de modelo cancelada")
                                            }
                                            val read = input.read(buffer)
                                            if (read < 0) break
                                            output.write(buffer, 0, read)
                                        }
                                    }
                                }
                                if (tempFile.exists() && tempFile.length() > 20_000_000L) {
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
                                    "size=$len"
                                }
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    call.cancel()
                    runCatching { tempFile.delete() }
                    throw ce
                } catch (t: Throwable) {
                    runCatching { tempFile.delete() }
                    t.message ?: t.javaClass.simpleName
                }

                if (resOrError == "OK" && modelFile.exists()) {
                    return@withLock modelFile
                } else {
                    lastDownloadError = resOrError
                }
            }
            ffmpegBridge.reportDiagnosticError(
                "KaraokeONNX",
                "Falló la descarga del modelo ONNX: $lastDownloadError",
                RuntimeException(lastDownloadError)
            )
            null
        }
    }

    suspend fun separateStems(
        inputFilePath: String,
        outputInstrumentalFile: File,
        exportFormat: String,
        shouldStop: () -> Boolean = { false },
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): FfmpegExecResult = withContext(Dispatchers.IO) {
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
            if (!convertRes.success || !tempWav.exists()) {
                return@withContext convertRes
            }

            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")

            var aiSuccess = false
            var fallbackReason = "Model not downloaded"

            onProgress(20, "Verificando modelo IA...")
            val modelFile = ensureModelDownloaded(shouldStop = shouldStop)
            if (modelFile != null && modelFile.exists()) {
                try {
                    val env = OrtEnvironment.getEnvironment()
                    val sessionOptions = OrtSession.SessionOptions().apply {
                        setIntraOpNumThreads(2)
                        setMemoryPatternOptimization(false)
                        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                    }
                    try {
                        val session = env.createSession(modelFile.absolutePath, sessionOptions)
                        try {
                            val processor = MdxNetAudioProcessor(
                                session = session,
                                env = env,
                                shouldStop = shouldStop,
                                onProgress = { fraction ->
                                    val pct = (25 + (fraction * 60f)).toInt().coerceIn(25, 85)
                                    onProgress(pct, "Separando voces con IA ($pct%)")
                                }
                            )
                            processor.processWav(tempWav, tempInstrumentalWav)
                            if (tempInstrumentalWav.exists() && tempInstrumentalWav.length() > 0L) {
                                aiSuccess = true
                            } else {
                                fallbackReason = "Processed wav empty"
                            }
                        } finally {
                            runCatching { session.close() }
                        }
                    } finally {
                        runCatching { sessionOptions.close() }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    fallbackReason = t.message ?: t.javaClass.simpleName
                    ffmpegBridge.reportDiagnosticError("KaraokeONNX", "Error ejecutando ONNX Runtime", t)
                }
            } else {
                fallbackReason = lastDownloadError
            }

            coroutineContext.ensureActive()
            if (shouldStop()) throw CancellationException("Proceso cancelado")

            val finalExecutionResult = if (aiSuccess) {
                FfmpegExecResult(success = true, output = "ONNX-AI")
            } else {
                onProgress(55, "Procesando filtro instrumental FFmpeg...")
                val vocalRemovalFilter =
                    "[0:a]asplit=2[low][high];" +
                    "[low]lowpass=f=140,volume=1.2[bass];" +
                    "[high]highpass=f=140,stereotools=mlev=0.015625:slev=1.45,equalizer=f=1500:t=q:w=1.2:g=-6,equalizer=f=3200:t=q:w=1.5:g=-5[side];" +
                    "[bass][side]amix=inputs=2:duration=first:normalize=0,alimiter=limit=0.95[out]"

                val separateCmd = listOf(
                    "-y", "-i", tempWav.absolutePath,
                    "-filter_complex", vocalRemovalFilter,
                    "-map", "[out]",
                    "-ar", "44100", "-ac", "2", "-sample_fmt", "s16",
                    tempInstrumentalWav.absolutePath
                )
                val res = ffmpegBridge.executeCommand(separateCmd)
                if (!res.success) {
                    return@withContext res
                }
                FfmpegExecResult(success = true, output = "FFmpeg-Fallback: $fallbackReason")
            }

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

    suspend fun createKaraokeVideo(
        videoInputPath: String,
        instrumentalAudioPath: String,
        outputVideoFile: File
    ): FfmpegExecResult = withContext(Dispatchers.IO) {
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
        ffmpegBridge.executeCommand(cmd)
    }
}
