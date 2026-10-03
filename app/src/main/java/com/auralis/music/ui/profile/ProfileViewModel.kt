package com.auralis.music.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auralis.music.core.model.Playlist
import com.auralis.music.core.model.Track
import com.auralis.music.data.repository.HistoryRepository
import com.auralis.music.data.repository.PlaylistRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ProfileTab {
    FAVORITES,
    HISTORY
}

class ProfileViewModel(
    private val playlistRepository: PlaylistRepository,
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(ProfileTab.FAVORITES)
    val selectedTab: StateFlow<ProfileTab> = _selectedTab.asStateFlow()

    val favorites: StateFlow<List<Track>> = playlistRepository.getFavoriteTracks()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val history: StateFlow<List<Track>> = historyRepository.getRecentHistory(50)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val playlists: StateFlow<List<Playlist>> = playlistRepository.getAllPlaylists()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun selectTab(tab: ProfileTab) {
        _selectedTab.value = tab
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            playlistRepository.toggleFavorite(track)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory()
        }
    }

    class Factory(
        private val playlistRepository: PlaylistRepository,
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(playlistRepository, historyRepository) as T
        }
    }
}
