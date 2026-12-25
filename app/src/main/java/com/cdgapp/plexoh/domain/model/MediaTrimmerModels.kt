package com.cdgapp.plexoh.domain.model

enum class TrimEngineUsed(val label: String) {
    FFMPEG("FFmpeg (-c copy)"),
    MEDIA3("Media3 Transformer")
}

data class TrimMediaRequest(
    val sourceItem: LibraryItem,
    val startMs: Long,
    val endMs: Long,
    val outputName: String,
    val extractAudioOnly: Boolean = false,
    val replaceOriginal: Boolean = false
)

data class TrimMediaResult(
    val updatedItem: LibraryItem,
    val engineUsed: TrimEngineUsed,
    val usedFallback: Boolean = false,
    val fallbackWarning: String? = null
)

sealed interface MediaTrimmerUiState {
    data object Idle : MediaTrimmerUiState
    data class Trimming(
        val progress: Float,
        val activeEngineLabel: String
    ) : MediaTrimmerUiState
    data class Success(val result: TrimMediaResult) : MediaTrimmerUiState
    data class Error(val message: String) : MediaTrimmerUiState
}
