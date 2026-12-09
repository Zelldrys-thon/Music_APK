package com.auralis.music.ui.search

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.auralis.music.AuralisApplication
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.databinding.DialogSearchTracksBinding
import com.auralis.music.ui.adapter.TrackRowAdapter
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import com.auralis.music.ui.playlist.SelectPlaylistBottomSheet
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class SearchBottomSheetDialogFragment : ZelloraBottomSheetDialogFragment() {
    override val expandFullHeight: Boolean = true

    private var _binding: DialogSearchTracksBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val searchQueryFlow = MutableStateFlow("")
    private lateinit var searchAdapter: TrackRowAdapter
    private var searchResults: List<Track> = emptyList()
    private var searchJob: kotlinx.coroutines.Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogSearchTracksBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        observeSearch()
    }

    private fun setupRecyclerView() {
        searchAdapter = TrackRowAdapter(
            onTrackClick = { track ->
                container.globalMusicPlayer.playTrack(track, searchResults)
                (activity as? com.auralis.music.ui.MainActivity)?.openNowPlayingPlayer()
                dismiss()
            },
            onFavoriteToggle = { track ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val isFav = container.playlistRepository.toggleFavorite(track)
                    val msg = if (isFav) "Ditambahkan ke Favorit" else "Dihapus dari Favorit"
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                }
            },
            onMoreOptionsClick = { track ->
                SelectPlaylistBottomSheet.newInstance(track).show(
                    parentFragmentManager,
                    "search_add_to_playlist"
                )
            }
        )

        binding.rvSearchResults.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = searchAdapter
        }
    }

    private fun setupListeners() {
        binding.btnCloseSearch.setOnClickListener {
            dismiss()
        }

        binding.etSearchQuery.doAfterTextChanged { text ->
            searchQueryFlow.value = text?.toString()?.trim() ?: ""
        }
    }

    private fun observeSearch() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                searchQueryFlow
                    .debounce(400)
                    .distinctUntilChanged()
                    .collect { query ->
                        if (query.length < 2) {
                            searchJob?.cancel()
                            binding.pbSearchLoading.visibility = View.INVISIBLE
                            binding.rvSearchResults.visibility = View.GONE
                            binding.tvSearchEmpty.visibility = View.VISIBLE
                            binding.tvSearchEmpty.text = "Cari judul lagu, artis, atau tempel link Spotify..."
                        } else {
                            performSearch(query)
                        }
                    }
            }
        }
    }

    private fun performSearch(query: String) {
        searchJob?.cancel()
        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            binding.pbSearchLoading.visibility = View.VISIBLE
            container.musicRepository.searchTracks(query).collect { resource ->
                when (resource) {
                    is Resource.Loading -> {
                        binding.pbSearchLoading.visibility = View.VISIBLE
                    }
                    is Resource.Success -> {
                        binding.pbSearchLoading.visibility = View.INVISIBLE
                        searchResults = resource.data
                        if (searchResults.isEmpty()) {
                            binding.rvSearchResults.visibility = View.GONE
                            binding.tvSearchEmpty.visibility = View.VISIBLE
                            binding.tvSearchEmpty.text = "Tidak ada lagu ditemukan untuk \"$query\"."
                        } else {
                            binding.tvSearchEmpty.visibility = View.GONE
                            binding.rvSearchResults.visibility = View.VISIBLE
                            searchAdapter.submitList(searchResults)
                        }
                    }
                    is Resource.Error -> {
                        binding.pbSearchLoading.visibility = View.INVISIBLE
                        binding.rvSearchResults.visibility = View.GONE
                        binding.tvSearchEmpty.visibility = View.VISIBLE
                        binding.tvSearchEmpty.text = "Gagal memuat hasil: ${resource.message}"
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): SearchBottomSheetDialogFragment = SearchBottomSheetDialogFragment()
    }
}
