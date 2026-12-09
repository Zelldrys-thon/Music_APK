package com.auralis.music.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.repository.MusicRepository
import com.auralis.music.data.repository.PlaylistRepository
import com.auralis.music.data.repository.SearchHistoryStore
import com.auralis.music.player.GlobalMusicPlayer
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class SearchViewModel(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val searchHistoryStore: SearchHistoryStore,
    val globalMusicPlayer: GlobalMusicPlayer
) : ViewModel() {

    val trendingQueries = listOf(
        "Pop Indonesia",
        "Tulus",
        "Hindia",
        "Lo-Fi",
        "Acoustic",
        "Jazz",
        "Rock",
        "Dangdut"
    )

    val searchHistory: StateFlow<List<String>> = searchHistoryStore.history

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _searchResults = MutableStateFlow<Resource<List<Track>>>(Resource.Success(emptyList()))
    val searchResults: StateFlow<Resource<List<Track>>> = _searchResults.asStateFlow()

    private val _recommendedTracks = MutableStateFlow<Resource<List<Track>>>(Resource.Loading)
    val recommendedTracks: StateFlow<Resource<List<Track>>> = _recommendedTracks.asStateFlow()

    private var searchJob: Job? = null
    private var lastExecutedQuery: String = ""

    init {
        loadRecommendations()
        observeQueryChanges()
    }

    private fun loadRecommendations() {
        viewModelScope.launch {
            musicRepository.getRecommendedTracks(10).collect { res ->
                _recommendedTracks.value = res
            }
        }
    }

    private fun observeQueryChanges() {
        viewModelScope.launch {
            _query
                .debounce(380)
                .distinctUntilChanged()
                .collect { q ->
                    val trimmed = q.trim()
                    if (trimmed.length < 2) {
                        searchJob?.cancel()
                        lastExecutedQuery = ""
                        _searchResults.value = Resource.Success(emptyList())
                    } else if (trimmed != lastExecutedQuery) {
                        performSearch(trimmed)
                    }
                }
        }
    }

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    fun submitSearch(queryText: String) {
        val trimmed = queryText.trim()
        _query.value = trimmed
        if (trimmed.length >= 2) {
            searchHistoryStore.addQuery(trimmed)
            if (trimmed != lastExecutedQuery) {
                performSearch(trimmed)
            }
        }
    }

    private fun performSearch(q: String) {
        lastExecutedQuery = q
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            musicRepository.searchTracks(q).collect { result ->
                _searchResults.value = result
            }
        }
    }

    fun onTrackSelected(track: Track, currentResults: List<Track>) {
        val currentQ = _query.value.trim()
        if (currentQ.length >= 2) {
            searchHistoryStore.addQuery(currentQ)
        }
        globalMusicPlayer.playTrack(track, currentResults)
    }

    fun removeHistoryItem(q: String) {
        searchHistoryStore.removeQuery(q)
    }

    fun clearAllHistory() {
        searchHistoryStore.clearAll()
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
            _searchResults.value = updateList(_searchResults.value)
            _recommendedTracks.value = updateList(_recommendedTracks.value)
        }
    }

    class Factory(
        private val musicRepository: MusicRepository,
        private val playlistRepository: PlaylistRepository,
        private val searchHistoryStore: SearchHistoryStore,
        private val globalMusicPlayer: GlobalMusicPlayer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(
                musicRepository,
                playlistRepository,
                searchHistoryStore,
                globalMusicPlayer
            ) as T
        }
    }
}
