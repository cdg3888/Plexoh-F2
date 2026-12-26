package com.cdgapp.plexoh.karaoke.data.worker

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class KaraokeEnqueueOutcome {
    ENQUEUED_NEW,
    ALREADY_ACTIVE
}

data class KaraokeEnqueueResult(
    val uniqueWorkName: String,
    val outcome: KaraokeEnqueueOutcome,
    val workId: UUID?
)

data class KaraokeJobUiItem(
    val id: UUID,
    val title: String,
    val stage: String,
    val progress: Int,
    val state: WorkInfo.State,
    val errorMessage: String? = null
)

object KaraokeWorkScheduler {

    suspend fun enqueueOrObserveExisting(
        workManager: WorkManager,
        inputPath: String,
        outputType: String,
        format: String,
        title: String
    ): KaraokeEnqueueResult {
        val cleanInput = inputPath.trim()
        val normalizedType = outputType.trim().lowercase()
        val normalizedFormat = if (normalizedType == "karaoke_video") "mp4" else format.trim().lowercase()
        val cleanTitle = title.trim().ifBlank { "Audio Local" }
        val uniqueName = KaraokeStudioWorker.buildUniqueWorkName(cleanInput, normalizedType, normalizedFormat)

        val existingActive = withContext(Dispatchers.IO) {
            runCatching {
                workManager.getWorkInfosForUniqueWork(uniqueName).get()
                    .firstOrNull { !it.state.isFinished }
            }.getOrNull()
        }

        if (existingActive != null) {
            return KaraokeEnqueueResult(
                uniqueWorkName = uniqueName,
                outcome = KaraokeEnqueueOutcome.ALREADY_ACTIVE,
                workId = existingActive.id
            )
        }

        val request = OneTimeWorkRequestBuilder<KaraokeStudioWorker>()
            .setInputData(
                workDataOf(
                    KaraokeStudioWorker.KEY_INPUT_PATH to cleanInput,
                    KaraokeStudioWorker.KEY_OUTPUT_TYPE to normalizedType,
                    KaraokeStudioWorker.KEY_FORMAT to normalizedFormat,
                    KaraokeStudioWorker.KEY_TITLE to cleanTitle
                )
            )
            .addTag(KaraokeStudioWorker.TAG_KARAOKE_WORK)
            .addTag(uniqueName)
            .build()

        // KEEP may intentionally discard this request if another caller enqueues the same
        // unique work between the initial lookup and this transaction. In that case request.id
        // is NOT the ID WorkManager retained, so query the unique chain after enqueue completes.
        val retainedWorkInfos = withContext(Dispatchers.IO) {
            workManager.enqueueUniqueWork(
                uniqueName,
                ExistingWorkPolicy.KEEP,
                request
            ).result.get()
            workManager.getWorkInfosForUniqueWork(uniqueName).get()
        }

        // Prefer our request if it is present; otherwise KEEP retained a competing request.
        // Looking at all states also handles a very short job that finishes before this query.
        val retainedWork = retainedWorkInfos.firstOrNull { it.id == request.id }
            ?: retainedWorkInfos.firstOrNull { !it.state.isFinished }
            ?: retainedWorkInfos.firstOrNull()
        val retainedId = retainedWork?.id ?: request.id
        val wasEnqueued = retainedWork == null || retainedWork.id == request.id
        return KaraokeEnqueueResult(
            uniqueWorkName = uniqueName,
            outcome = if (wasEnqueued) {
                KaraokeEnqueueOutcome.ENQUEUED_NEW
            } else {
                KaraokeEnqueueOutcome.ALREADY_ACTIVE
            },
            workId = retainedId
        )
    }

    fun mapWorkInfos(infos: List<WorkInfo>): List<KaraokeJobUiItem> {
        return infos.map { info ->
            val progressPct = info.progress.getInt(KaraokeStudioWorker.KEY_PROGRESS, 0).coerceIn(0, 100)
            val title = info.progress.getString(KaraokeStudioWorker.KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: info.outputData.getString(KaraokeStudioWorker.KEY_TITLE)?.takeIf { it.isNotBlank() }
                ?: "Pista de Karaoke"
            val stage = info.progress.getString(KaraokeStudioWorker.KEY_STAGE)
                ?.takeIf { it.isNotBlank() }
                ?: when (info.state) {
                    WorkInfo.State.RUNNING -> "Procesando pista..."
                    WorkInfo.State.ENQUEUED -> "En cola..."
                    WorkInfo.State.SUCCEEDED -> "Completado"
                    WorkInfo.State.FAILED -> "Falló"
                    WorkInfo.State.CANCELLED -> "Cancelado"
                    WorkInfo.State.BLOCKED -> "Esperando..."
                }
            val error = info.outputData.getString(KaraokeStudioWorker.KEY_ERROR)
                ?: if (info.state == WorkInfo.State.FAILED) "El proceso terminó con error." else null
            KaraokeJobUiItem(
                id = info.id,
                title = title,
                stage = stage,
                progress = progressPct,
                state = info.state,
                errorMessage = error
            )
        }
    }
}
