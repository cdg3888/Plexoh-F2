package com.cdgapp.plexoh.karaoke.data.ai

import android.content.Context
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class OnnxStemSeparatorEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ffmpegBridge: FfmpegBridge
) {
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

        val separateRes = ffmpegBridge.executeCommand(separateCmd)
        if (!separateRes.success || !tempInstrumentalWav.exists()) {
            runCatching { tempWav.delete() }
            return@withContext separateRes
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
