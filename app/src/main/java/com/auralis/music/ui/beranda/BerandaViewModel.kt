package com.auralis.music.ui.beranda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auralis.music.AuralisApplication
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.repository.HistoryRepository
import com.auralis.music.data.repository.MusicRepository
import com.auralis.music.data.repository.PlaylistRepository
import com.auralis.music.player.GlobalMusicPlayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BerandaViewModel(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val historyRepository: HistoryRepository,
    val globalMusicPlayer: GlobalMusicPlayer,
    private val cachedBerandaTracksSink: MutableStateFlow<List<Track>>? = null
) : ViewModel() {

    val categories = listOf(
        "Semua",
        "Pop Indonesia",
        "Acoustic",
        "Rock",
        "Dangdut",
        "R&B",
        "Jazz",
        "Lo-Fi"
    )

    private val _trendingTracks = MutableStateFlow<Resource<List<Track>>>(Resource.Loading)
    val trendingTracks: StateFlow<Resource<List<Track>>> = _trendingTracks.asStateFlow()

    private val _recommendationTracks = MutableStateFlow<Resource<List<Track>>>(Resource.Loading)
    val recommendationTracks: StateFlow<Resource<List<Track>>> = _recommendationTracks.asStateFlow()

    private val _heroTrack = MutableStateFlow<Track?>(null)
    val heroTrack: StateFlow<Track?> = _heroTrack.asStateFlow()

    val recentHistory: StateFlow<List<Track>> = historyRepository.getRecentHistory(12)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var currentCategory = "Semua"
    private var trendingJob: Job? = null
    private var recommendationJob: Job? = null

    init {
        loadData()
    }

    fun loadData() {
        loadTrending()
        loadRecommendations(currentCategory)
    }

    private fun loadTrending() {
        trendingJob?.cancel()
        trendingJob = viewModelScope.launch {
            musicRepository.getTrendingTracks(10).collect { result ->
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
        if (currentCategory == category) return
        currentCategory = category
        loadRecommendations(category)
    }

    private fun loadRecommendations(category: String) {
        recommendationJob?.cancel()
        _recommendationTracks.value = Resource.Loading
        recommendationJob = viewModelScope.launch {
            val flow = if (category == "Semua") {
                musicRepository.getTrendingTracks(18)
            } else {
                musicRepository.getTracksByGenre(category)
            }
            flow.collect { result ->
                val ranked = rankByMostListenedGlobally(result)
                _recommendationTracks.value = ranked
                if (category == "Semua" && ranked is Resource.Success && ranked.data.isNotEmpty()) {
                    cachedBerandaTracksSink?.value = ranked.data
                }
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val isNowFav = playlistRepository.toggleFavorite(track)
            val updateList: (Resource<List<Track>>) -> Resource<List<Track>> = { res ->
                if (res is Resource.Success) {
                    Resource.Success(res.data.map {
                        if (it.id == track.id) it.copy(isFavorite = isNowFav) else it
                    })
                } else res
            }
            _trendingTracks.value = updateList(_trendingTracks.value)
            _recommendationTracks.value = updateList(_recommendationTracks.value)
        }
    }

    fun playTrack(track: Track, queue: List<Track>) {
        globalMusicPlayer.playTrack(track, queue)
    }

    class Factory(
        private val musicRepository: MusicRepository,
        private val playlistRepository: PlaylistRepository,
        private val historyRepository: HistoryRepository,
        private val globalMusicPlayer: GlobalMusicPlayer,
        private val cachedBerandaTracksSink: MutableStateFlow<List<Track>>? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BerandaViewModel(
                musicRepository,
                playlistRepository,
                historyRepository,
                globalMusicPlayer,
                cachedBerandaTracksSink
            ) as T
        }
    }

    companion object {
        internal fun rankByMostListenedGlobally(
            result: Resource<List<Track>>
        ): Resource<List<Track>> {
            if (result !is Resource.Success) return result
            return Resource.Success(
                result.data
                    .distinctBy { it.id }
                    .sortedByDescending { it.playCount }
            )
        }
    }
}
