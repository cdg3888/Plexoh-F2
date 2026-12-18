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
        "https://huggingface.co/Blane187/all_public_uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx"
    )

    suspend fun ensureModelDownloaded(): File? = withContext(Dispatchers.IO) {
        val modelsDir = File(context.filesDir, "onnx_models").apply { mkdirs() }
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
        var aiOutput = ""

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
                    }
                } finally {
                    runCatching { session.close() }
                }
            }.onFailure { e ->
                aiOutput = e.message ?: e.javaClass.simpleName
            }
        }

        val separateRes = if (aiSuccess) {
            FfmpegExecResult(success = true, output = "ONNX Neural Stem Separation successful")
        } else {
            val vocalRemovalFilter =
                "[0:a]asplit=2[low][high];" +
                "[low]lowpass=f=160,volume=1.15[bass];" +
                "[high]highpass=f=160,stereotools=mlev=0.015625:slev=1.25,bandreject=f=1800:width_type=h:w=1600[side];" +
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
            res
        }

        if (!tempInstrumentalWav.exists() || tempInstrumentalWav.length() == 0L) {
            runCatching { tempWav.delete() }
            return@withContext FfmpegExecResult(success = false, output = "Instrumental wav creation failed: $aiOutput")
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
        exportRes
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
