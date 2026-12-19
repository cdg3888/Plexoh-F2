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
import kotlinx.coroutines.Dispatchers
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

    private var lastDownloadError = "Model not downloaded"

    suspend fun ensureModelDownloaded(): File? = withContext(Dispatchers.IO) {
        val modelsDir = File(context.filesDir, "onnx_models").apply { mkdirs() }
        val modelFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx")
        if (modelFile.exists() && modelFile.length() > 20_000_000L) {
            return@withContext modelFile
        }
        if (modelFile.exists()) modelFile.delete()

        for (url in modelUrls) {
            val resOrError = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Android) Plexoh/1.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@runCatching "HTTP ${response.code}"
                    }
                    val body = response.body ?: return@runCatching "Empty body"
                    val tempFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx.tmp")
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    }
                    if (tempFile.exists() && tempFile.length() > 20_000_000L) {
                        tempFile.renameTo(modelFile)
                        "OK"
                    } else {
                        val len = tempFile.length()
                        tempFile.delete()
                        "size=$len"
                    }
                }
            }
            if (resOrError.isSuccess && resOrError.getOrNull() == "OK" && modelFile.exists()) {
                return@withContext modelFile
            } else {
                lastDownloadError = resOrError.getOrNull() ?: resOrError.exceptionOrNull()?.message ?: "Unknown error"
            }
        }
        ffmpegBridge.reportDiagnosticError("KaraokeONNX", "Falló la descarga del modelo ONNX: $lastDownloadError", RuntimeException(lastDownloadError))
        null
    }

    suspend fun separateStems(
        inputFilePath: String,
        outputInstrumentalFile: File,
        exportFormat: String
    ): FfmpegExecResult = withContext(Dispatchers.IO) {
        val tempWav = File(ffmpegBridge.getCacheDir(), "stem_input_${System.currentTimeMillis()}.wav")
        val convertCmd = listOf(
            "-y", "-i", inputFilePath,
            "-ar", "44100", "-ac", "2", "-sample_fmt", "s16",
            tempWav.absolutePath
        )
        val convertRes = ffmpegBridge.executeCommand(convertCmd)
        if (!convertRes.success || !tempWav.exists()) {
            return@withContext convertRes
        }

        val tempInstrumentalWav = File(ffmpegBridge.getCacheDir(), "stem_inst_${System.currentTimeMillis()}.wav")
        var aiSuccess = false
        var fallbackReason = "Model not downloaded"

        val modelFile = ensureModelDownloaded()
        if (modelFile != null && modelFile.exists()) {
            runCatching {
                val env = OrtEnvironment.getEnvironment()
                val sessionOptions = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(4)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                val session = env.createSession(modelFile.absolutePath, sessionOptions)
                try {
                    val processor = MdxNetAudioProcessor(session, env)
                    processor.processWav(tempWav, tempInstrumentalWav)
                    if (tempInstrumentalWav.exists() && tempInstrumentalWav.length() > 0L) {
                        aiSuccess = true
                    } else {
                        fallbackReason = "Processed wav empty"
                    }
                } finally {
                    runCatching { session.close() }
                }
            }.onFailure { e ->
                fallbackReason = e.message ?: e.javaClass.simpleName
                ffmpegBridge.reportDiagnosticError("KaraokeONNX", "Error ejecutando ONNX Runtime", e)
            }
        } else {
            fallbackReason = lastDownloadError
        }

        val finalExecutionResult = if (aiSuccess) {
            FfmpegExecResult(success = true, output = "ONNX-AI")
        } else {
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
                runCatching { tempWav.delete() }
                return@withContext res
            }
            FfmpegExecResult(success = true, output = "FFmpeg-Fallback: $fallbackReason")
        }

        if (!tempInstrumentalWav.exists() || tempInstrumentalWav.length() == 0L) {
            runCatching { tempWav.delete() }
            return@withContext FfmpegExecResult(success = false, output = "Instrumental wav creation failed")
        }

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
        runCatching {
            tempWav.delete()
            tempInstrumentalWav.delete()
        }
        if (exportRes.success) {
            FfmpegExecResult(success = true, output = finalExecutionResult.output)
        } else {
            exportRes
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
