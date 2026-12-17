package com.cdgapp.plexoh.karaoke.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cdgapp.plexoh.karaoke.data.lyrics.LrclibLyricsRepository
import com.cdgapp.plexoh.karaoke.data.lyrics.LyricLine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class KaraokeStudioUiState(
    val isSearchingLyrics: Boolean = false,
    val lyrics: List<LyricLine> = emptyList(),
    val feedbackMessage: String? = null
)

@HiltViewModel
class KaraokeStudioViewModel @Inject constructor(
    private val lyricsRepository: LrclibLyricsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(KaraokeStudioUiState())
    val uiState: StateFlow<KaraokeStudioUiState> = _uiState.asStateFlow()

    fun searchLyrics(track: String, artist: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingLyrics = true, feedbackMessage = null) }
            val results = lyricsRepository.searchLyrics(track, artist)
            _uiState.update {
                it.copy(
                    isSearchingLyrics = false,
                    lyrics = results,
                    feedbackMessage = if (results.isEmpty()) "No se encontraron letras sincronizadas" else "Letras cargadas con éxito"
                )
            }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }
}
