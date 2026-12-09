package com.auralis.music.ui.search

import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.auralis.music.AuralisApplication
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.databinding.FragmentSearchBinding
import com.auralis.music.ui.MainActivity
import com.auralis.music.ui.adapter.CategoryChipAdapter
import com.auralis.music.ui.adapter.SearchHistoryAdapter
import com.auralis.music.ui.adapter.SearchSuggestionAdapter
import com.auralis.music.ui.adapter.TrackRowAdapter
import com.auralis.music.ui.common.UiAnimations
import com.auralis.music.ui.playlist.SelectPlaylistBottomSheet
import kotlinx.coroutines.launch

class SearchFragment : Fragment() {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SearchViewModel by activityViewModels {
        val container = (requireActivity().application as AuralisApplication).container
        SearchViewModel.Factory(
            musicRepository = container.musicRepository,
            playlistRepository = container.playlistRepository,
            searchHistoryStore = container.searchHistoryStore,
            globalMusicPlayer = container.globalMusicPlayer
        )
    }

    private lateinit var historyAdapter: SearchHistoryAdapter
    private lateinit var suggestionAdapter: SearchSuggestionAdapter
    private lateinit var trendingQueryAdapter: CategoryChipAdapter
    private lateinit var recommendationAdapter: TrackRowAdapter
    private lateinit var resultsAdapter: TrackRowAdapter

    private var currentResults: List<Track> = emptyList()
    private var currentRecommendations: List<Track> = emptyList()
    private var isUpdatingEditText = false
    private var searchPulse: ObjectAnimator? = null
    private var suggestionJob: kotlinx.coroutines.Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupAdapters()
        setupListeners()
        observeViewModel()

        // Restore query if already present in ViewModel
        val savedQuery = viewModel.query.value
        if (savedQuery.isNotEmpty() && binding.etSearchQuery.text?.toString() != savedQuery) {
            isUpdatingEditText = true
            binding.etSearchQuery.setText(savedQuery)
            binding.etSearchQuery.setSelection(savedQuery.length)
            isUpdatingEditText = false
        }
    }

    fun applyExternalQuery(query: String) {
        if (query.isBlank()) return
        if (_binding != null) {
            isUpdatingEditText = true
            binding.etSearchQuery.setText(query)
            binding.etSearchQuery.setSelection(query.length)
            isUpdatingEditText = false
        }
        viewModel.submitSearch(query)
    }

    private fun setupAdapters() {
        historyAdapter = SearchHistoryAdapter(
            onHistoryClick = { query ->
                applyExternalQuery(query)
            },
            onDeleteClick = { query ->
                viewModel.removeHistoryItem(query)
            }
        )
        binding.rvSearchHistory.adapter = historyAdapter

        trendingQueryAdapter = CategoryChipAdapter(viewModel.trendingQueries) { tag ->
            applyExternalQuery(tag)
        }
        binding.rvTrendingQueries.adapter = trendingQueryAdapter

        recommendationAdapter = TrackRowAdapter(
            onTrackClick = { track ->
                viewModel.onTrackSelected(track, currentRecommendations)
                (activity as? MainActivity)?.openNowPlayingPlayer()
            },
            onFavoriteToggle = { track ->
                viewModel.toggleFavorite(track)
            },
            onMoreOptionsClick = { track ->
                SelectPlaylistBottomSheet.newInstance(track).show(
                    parentFragmentManager,
                    "search_rec_add_playlist"
                )
            },
            onArtistClick = { track ->
                if (track.artistName.isNotBlank()) {
                    applyExternalQuery(track.artistName)
                }
            }
        )
        binding.rvSearchRecommendations.adapter = recommendationAdapter

        resultsAdapter = TrackRowAdapter(
            onTrackClick = { track ->
                viewModel.onTrackSelected(track, currentResults)
                (activity as? MainActivity)?.openNowPlayingPlayer()
            },
            onFavoriteToggle = { track ->
                viewModel.toggleFavorite(track)
            },
            onMoreOptionsClick = { track ->
                SelectPlaylistBottomSheet.newInstance(track).show(
                    parentFragmentManager,
                    "search_result_add_playlist"
                )
            },
            onArtistClick = { track ->
                if (track.artistName.isNotBlank()) {
                    applyExternalQuery(track.artistName)
                }
            }
        )
        binding.rvSearchResults.adapter = resultsAdapter

        suggestionAdapter = SearchSuggestionAdapter { selectedSuggestion ->
            binding.rvSearchSuggestions.visibility = View.GONE
            applyExternalQuery(selectedSuggestion)
        }
        binding.rvSearchSuggestions.apply {
            layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
            adapter = suggestionAdapter
        }
    }

    private fun setupListeners() {
        binding.etSearchQuery.doAfterTextChanged { text ->
            if (!isUpdatingEditText) {
                val q = text?.toString() ?: ""
                updateSuggestions(q)
                viewModel.updateQuery(q)
            }
        }

        binding.etSearchQuery.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val q = binding.etSearchQuery.text?.toString()?.trim() ?: ""
                binding.rvSearchSuggestions.visibility = View.GONE
                viewModel.submitSearch(q)
                true
            } else {
                false
            }
        }

        binding.tvClearSearchHistory.setOnClickListener {
            viewModel.clearAllHistory()
            Toast.makeText(requireContext(), "Riwayat pencarian dihapus", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSuggestions(query: String) {
        suggestionJob?.cancel()
        val clean = query.trim()
        if (clean.length < 2) {
            binding.rvSearchSuggestions.visibility = View.GONE
            return
        }
        val local = (requireActivity().application as AuralisApplication).container.cachedBerandaTracks.value
        suggestionJob = viewLifecycleOwner.lifecycleScope.launch {
            val suggestions = SearchSuggestionProvider.fetchSuggestions(clean, local, maxItems = 5)
            if (_binding == null) return@launch
            if (suggestions.isEmpty()) {
                binding.rvSearchSuggestions.visibility = View.GONE
            } else {
                suggestionAdapter.submitList(suggestions)
                binding.rvSearchSuggestions.visibility = View.VISIBLE
            }
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.searchHistory.collect { history ->
                        if (history.isEmpty()) {
                            binding.sectionSearchHistory.visibility = View.GONE
                        } else {
                            binding.sectionSearchHistory.visibility = View.VISIBLE
                            historyAdapter.submitList(history)
                        }
                    }
                }

                launch {
                    viewModel.recommendedTracks.collect { resource ->
                        if (resource is Resource.Success) {
                            currentRecommendations = resource.data
                            recommendationAdapter.submitList(resource.data)
                        }
                    }
                }

                launch {
                    viewModel.query.collect { q ->
                        val isSearching = q.trim().length >= 2
                        binding.scrollSearchDiscover.visibility = if (isSearching) View.GONE else View.VISIBLE
                        binding.layoutSearchResultsContainer.visibility = if (isSearching) View.VISIBLE else View.GONE
                    }
                }

                launch {
                    viewModel.searchResults.collect { resource ->
                        val isSearching = viewModel.query.value.trim().length >= 2
                        if (!isSearching) {
                            searchPulse?.cancel()
                            binding.pbSearchLoading.visibility = View.INVISIBLE
                            return@collect
                        }

                        when (resource) {
                            is Resource.Loading -> {
                                binding.pbSearchLoading.visibility = View.VISIBLE
                                binding.skeletonSearchResults.visibility = View.VISIBLE
                                binding.rvSearchResults.visibility = View.GONE
                                binding.tvSearchEmpty.visibility = View.GONE
                                searchPulse?.cancel()
                                searchPulse = UiAnimations.startSkeletonPulse(binding.skeletonSearchResults)
                            }
                            is Resource.Success -> {
                                searchPulse?.cancel()
                                binding.pbSearchLoading.visibility = View.INVISIBLE
                                binding.skeletonSearchResults.visibility = View.GONE
                                currentResults = resource.data
                                if (resource.data.isEmpty()) {
                                    binding.rvSearchResults.visibility = View.GONE
                                    binding.tvSearchEmpty.visibility = View.VISIBLE
                                    binding.tvSearchEmpty.text = "Tidak ada lagu ditemukan untuk \"${viewModel.query.value.trim()}\"."
                                } else {
                                    binding.tvSearchEmpty.visibility = View.GONE
                                    binding.rvSearchResults.visibility = View.VISIBLE
                                    resultsAdapter.submitList(resource.data)
                                }
                            }
                            is Resource.Error -> {
                                searchPulse?.cancel()
                                binding.pbSearchLoading.visibility = View.INVISIBLE
                                binding.skeletonSearchResults.visibility = View.GONE
                                binding.rvSearchResults.visibility = View.GONE
                                binding.tvSearchEmpty.visibility = View.VISIBLE
                                binding.tvSearchEmpty.text = resource.message
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        searchPulse?.cancel()
        _binding = null
    }

    companion object {
        fun newInstance(): SearchFragment = SearchFragment()
    }
}
