package com.auralis.music.ui.beranda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.repository.MusicRepository
import com.auralis.music.data.repository.PlaylistRepository
import com.auralis.music.player.GlobalMusicPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class BerandaViewModel(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    val globalMusicPlayer: GlobalMusicPlayer
) : ViewModel() {

    val categories = listOf(
        "Semua",
        "Trending",
        "Lo-Fi Chill",
        "Electronic",
        "Synthwave",
        "Acoustic Pop",
        "Rock",
        "Neoclassical"
    )

    private val _trendingTracks = MutableStateFlow<Resource<List<Track>>>(Resource.Loading)
    val trendingTracks: StateFlow<Resource<List<Track>>> = _trendingTracks.asStateFlow()

    private val _recommendationTracks = MutableStateFlow<Resource<List<Track>>>(Resource.Loading)
    val recommendationTracks: StateFlow<Resource<List<Track>>> = _recommendationTracks.asStateFlow()

    private val _heroTrack = MutableStateFlow<Track?>(null)
    val heroTrack: StateFlow<Track?> = _heroTrack.asStateFlow()

    private var currentCategory = "Semua"

    init {
        loadData()
    }

    fun loadData() {
        loadTrending()
        loadRecommendations(currentCategory)
    }

    private fun loadTrending() {
        viewModelScope.launch {
            musicRepository.getTrendingTracks(8).collect { result ->
                _trendingTracks.value = result
                if (result is Resource.Success && result.data.isNotEmpty()) {
                    if (_heroTrack.value == null) {
                        _heroTrack.value = result.data.first()
                    }
                }
            }
        }
    }

    fun selectCategory(category: String) {
        currentCategory = category
        loadRecommendations(category)
    }

    private fun loadRecommendations(category: String) {
        viewModelScope.launch {
            if (category == "Semua") {
                musicRepository.getAllTracks().collect { result ->
                    _recommendationTracks.value = result
                }
            } else {
                musicRepository.getTracksByGenre(category).collect { result ->
                    _recommendationTracks.value = result
                }
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            playlistRepository.toggleFavorite(track)
            loadData()
        }
    }

    fun playTrack(track: Track, queue: List<Track>) {
        globalMusicPlayer.playTrack(track, queue)
    }

    class Factory(
        private val musicRepository: MusicRepository,
        private val playlistRepository: PlaylistRepository,
        private val globalMusicPlayer: GlobalMusicPlayer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BerandaViewModel(musicRepository, playlistRepository, globalMusicPlayer) as T
        }
    }
}
