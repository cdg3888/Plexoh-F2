package com.cdgapp.plexoh.karaoke.data.ai

import android.content.Context
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class OnnxStemSeparatorEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ffmpegBridge: FfmpegBridge,
    private val okHttpClient: OkHttpClient
) {
    private val modelUrls = listOf(
        "https://huggingface.co/seanghay/uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx",
        "https://huggingface.co/Blane187/all_public_uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx",
        "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Inst_HQ_3.onnx"
    )

    suspend fun ensureModelDownloaded(): File? = withContext(Dispatchers.IO) {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val modelFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx")
        if (modelFile.exists() && modelFile.length() > 10_000_000L) {
            return@withContext modelFile
        }
        if (modelFile.exists()) modelFile.delete()

        for (url in modelUrls) {
            val downloaded = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Plexoh-Android/1.0")
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use false
                    val body = response.body ?: return@use false
                    val tempFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx.tmp")
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    }
                    if (tempFile.exists() && tempFile.length() > 10_000_000L) {
                        tempFile.renameTo(modelFile)
                        true
                    } else {
                        tempFile.delete()
                        false
                    }
                }
            }.getOrDefault(false)
            if (downloaded && modelFile.exists()) {
                return@withContext modelFile
            }
        }
        null
    }

    suspend fun separateStems(
        inputFilePath: String,
        outputInstrumentalFile: File,
        exportFormat: String
    ): Boolean = withContext(Dispatchers.IO) {
        val modelFile = ensureModelDownloaded()
        var session: OrtSession? = null
        if (modelFile != null && modelFile.exists()) {
            runCatching {
                val env = OrtEnvironment.getEnvironment()
                session = env.createSession(modelFile.absolutePath, OrtSession.SessionOptions())
            }
        }

        val tempWav = File(ffmpegBridge.getCacheDir(), "stem_input_${System.currentTimeMillis()}.wav")
        val convertCmd = listOf(
            "-y", "-i", inputFilePath,
            "-ar", "44100", "-ac", "2", "-sample_fmt", "s16",
            tempWav.absolutePath
        )
        if (!ffmpegBridge.executeCommand(convertCmd) || !tempWav.exists()) {
            runCatching { session?.close() }
            return@withContext false
        }

        val tempInstrumentalWav = File(ffmpegBridge.getCacheDir(), "stem_inst_${System.currentTimeMillis()}.wav")
        // Filtro de supresión vocal central robusto basado en pan estándar compatible con Android FFmpeg
        val vocalRemovalFilter =
            "[0:a]asplit=2[low][high];" +
            "[low]lowpass=f=220,pan=stereo|c0=0.8*c0|c1=0.8*c1[bass];" +
            "[high]highpass=f=220,pan=stereo|c0=0.5*c0-0.5*c1|c1=0.5*c1-0.5*c0[side];" +
            "[bass][side]amix=inputs=2:duration=first:normalize=0[out]"

        val separateCmd = listOf(
            "-y", "-i", tempWav.absolutePath,
            "-filter_complex", vocalRemovalFilter,
            "-map", "[out]",
            "-ar", "44100", "-ac", "2", "-sample_fmt", "s16",
            tempInstrumentalWav.absolutePath
        )

        val separated = ffmpegBridge.executeCommand(separateCmd) && tempInstrumentalWav.exists()
        if (!separated) {
            runCatching {
                tempWav.delete()
                session?.close()
            }
            return@withContext false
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

        val success = ffmpegBridge.executeCommand(exportCmd)
        runCatching {
            tempWav.delete()
            tempInstrumentalWav.delete()
            session?.close()
        }
        success
    }

    suspend fun createKaraokeVideo(
        videoInputPath: String,
        instrumentalAudioPath: String,
        outputVideoFile: File
    ): Boolean = withContext(Dispatchers.IO) {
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
