package com.cdgapp.plexoh.karaoke.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cdgapp.plexoh.karaoke.data.ai.OnnxStemSeparatorEngine
import com.cdgapp.plexoh.karaoke.domain.contracts.LibraryIndexerBridge
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class KaraokeStudioWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface KaraokeWorkerEntryPoint {
        fun stemSeparatorEngine(): OnnxStemSeparatorEngine
        fun libraryIndexerBridge(): LibraryIndexerBridge
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val inputPath = inputData.getString(KEY_INPUT_PATH) ?: return@withContext Result.failure()
        val outputType = inputData.getString(KEY_OUTPUT_TYPE) ?: "instrumental"
        val format = inputData.getString(KEY_FORMAT) ?: "wav"
        val title = inputData.getString(KEY_TITLE) ?: "Audio Karaoke"

        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            KaraokeWorkerEntryPoint::class.java
        )
        val engine = entryPoint.stemSeparatorEngine()
        val indexer = entryPoint.libraryIndexerBridge()

        val outputDir = if (outputType == "karaoke_video") {
            File(
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
                "Plexoh/Karaoke"
            ).apply { mkdirs() }
        } else {
            File(
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
                "Plexoh/Instrumentals"
            ).apply { mkdirs() }
        }

        val ext = if (outputType == "karaoke_video") "mp4" else format.lowercase()
        val outputFile = File(outputDir, "${title.replace(Regex("[^A-Za-z0-9 ]"), "")}_$outputType.$ext")

        val success = if (outputType == "karaoke_video") {
            val tempInst = File(applicationContext.cacheDir, "temp_inst_${System.currentTimeMillis()}.wav")
            val sepSuccess = engine.separateStems(inputPath, tempInst, "wav")
            if (sepSuccess) {
                val vidSuccess = engine.createKaraokeVideo(inputPath, tempInst.absolutePath, outputFile)
                tempInst.delete()
                vidSuccess
            } else false
        } else {
            engine.separateStems(inputPath, outputFile, format)
        }

        if (success && outputFile.exists()) {
            indexer.indexNewFile(
                filePath = outputFile.absolutePath,
                title = "$title ($outputType)",
                isInstrumental = outputType != "karaoke_video",
                isKaraoke = outputType == "karaoke_video"
            )
            Result.success(workDataOf(KEY_OUTPUT_PATH to outputFile.absolutePath))
        } else {
            Result.failure()
        }
    }

    companion object {
        const val KEY_INPUT_PATH = "key_input_path"
        const val KEY_OUTPUT_TYPE = "key_output_type"
        const val KEY_FORMAT = "key_format"
        const val KEY_TITLE = "key_title"
        const val KEY_OUTPUT_PATH = "key_output_path"
    }
}
