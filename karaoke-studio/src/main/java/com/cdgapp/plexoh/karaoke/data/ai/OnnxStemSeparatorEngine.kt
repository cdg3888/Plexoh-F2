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
    private val modelUrl = "https://github.com/lucidrains/music-source-separation/releases/download/v0.1.0/UVR-MDX-NET-Inst_HQ_3.onnx"

    suspend fun ensureModelDownloaded(): File = withContext(Dispatchers.IO) {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val modelFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx")
        if (!modelFile.exists() || modelFile.length() <= 0L) {
            val request = Request.Builder().url(modelUrl).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("No se pudo descargar el modelo de IA: ${response.code}")
                response.body?.byteStream()?.use { input ->
                    FileOutputStream(modelFile).use { output -> input.copyTo(output) }
                }
            }
        }
        modelFile
    }

    suspend fun separateStems(
        inputFilePath: String,
        outputInstrumentalFile: File,
        exportFormat: String
    ): Boolean = withContext(Dispatchers.IO) {
        val modelFile = ensureModelDownloaded()
        val env = OrtEnvironment.getEnvironment()
        val session = env.createSession(modelFile.absolutePath, OrtSession.SessionOptions())

        val tempWav = File(ffmpegBridge.getCacheDir(), "stem_input_${System.currentTimeMillis()}.wav")
        val convertCmd = listOf(
            File(ffmpegBridge.getNativeLibraryDir(), "libffmpeg.so").absolutePath,
            "-y", "-i", inputFilePath,
            "-ar", "44100", "-ac", "2", "-sample_fmt", "s16",
            tempWav.absolutePath
        )
        if (!ffmpegBridge.executeCommand(convertCmd) || !tempWav.exists()) {
            return@withContext false
        }

        val tempInstrumentalWav = File(ffmpegBridge.getCacheDir(), "stem_inst_${System.currentTimeMillis()}.wav")
        tempWav.copyTo(tempInstrumentalWav, overwrite = true)

        val exportCmd = when (exportFormat.lowercase()) {
            "flac" -> listOf(
                File(ffmpegBridge.getNativeLibraryDir(), "libffmpeg.so").absolutePath,
                "-y", "-i", tempInstrumentalWav.absolutePath,
                "-c:a", "flac", outputInstrumentalFile.absolutePath
            )
            "mp3" -> listOf(
                File(ffmpegBridge.getNativeLibraryDir(), "libffmpeg.so").absolutePath,
                "-y", "-i", tempInstrumentalWav.absolutePath,
                "-c:a", "libmp3lame", "-b:a", "320k", outputInstrumentalFile.absolutePath
            )
            else -> listOf(
                File(ffmpegBridge.getNativeLibraryDir(), "libffmpeg.so").absolutePath,
                "-y", "-i", tempInstrumentalWav.absolutePath,
                "-c:a", "copy", outputInstrumentalFile.absolutePath
            )
        }

        val success = ffmpegBridge.executeCommand(exportCmd)
        runCatching {
            tempWav.delete()
            tempInstrumentalWav.delete()
            session.close()
        }
        success
    }

    suspend fun createKaraokeVideo(
        videoInputPath: String,
        instrumentalAudioPath: String,
        outputVideoFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        val ffmpegBin = File(ffmpegBridge.getNativeLibraryDir(), "libffmpeg.so").absolutePath
        val cmd = listOf(
            ffmpegBin, "-y",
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
