package com.auralis.music.ui.beranda

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.databinding.FragmentBerandaBinding
import com.auralis.music.ui.adapter.CategoryChipAdapter
import com.auralis.music.ui.adapter.TrackRowAdapter
import com.auralis.music.ui.adapter.TrendingTrackAdapter
import com.auralis.music.ui.playlist.SelectPlaylistBottomSheet
import kotlinx.coroutines.launch

class BerandaFragment : Fragment() {

    private var _binding: FragmentBerandaBinding? = null
    private val binding get() = _binding!!

    private val viewModel: BerandaViewModel by viewModels {
        val container = (requireActivity().application as AuralisApplication).container
        BerandaViewModel.Factory(
            container.musicRepository,
            container.playlistRepository,
            container.globalMusicPlayer
        )
    }

    private lateinit var categoryAdapter: CategoryChipAdapter
    private lateinit var trendingAdapter: TrendingTrackAdapter
    private lateinit var recommendationAdapter: TrackRowAdapter

    private var currentTrendingList: List<Track> = emptyList()
    private var currentRecommendationList: List<Track> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBerandaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupCategoryPills()
        setupTrendingRecyclerView()
        setupRecommendationRecyclerView()
        setupListeners()
        observeViewModel()
    }

    private fun setupCategoryPills() {
        categoryAdapter = CategoryChipAdapter(viewModel.categories) { selectedCategory ->
            viewModel.selectCategory(selectedCategory)
        }
        binding.rvCategories.adapter = categoryAdapter
    }

    private fun setupTrendingRecyclerView() {
        trendingAdapter = TrendingTrackAdapter(
            onTrackClick = { track ->
                viewModel.playTrack(track, currentTrendingList)
                Toast.makeText(requireContext(), "Memutar: ${track.title}", Toast.LENGTH_SHORT).show()
            },
            onPlayClick = { track ->
                viewModel.playTrack(track, currentTrendingList)
            }
        )
        binding.rvTrending.adapter = trendingAdapter
    }

    private fun setupRecommendationRecyclerView() {
        recommendationAdapter = TrackRowAdapter(
            onTrackClick = { track ->
                viewModel.playTrack(track, currentRecommendationList)
                Toast.makeText(requireContext(), "Memutar: ${track.title}", Toast.LENGTH_SHORT).show()
            },
            onFavoriteToggle = { track ->
                viewModel.toggleFavorite(track)
                val msg = if (track.isFavorite) "Dihapus dari Favorit" else "Ditambahkan ke Favorit"
                Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
            },
            onMoreOptionsClick = { track ->
                SelectPlaylistBottomSheet.newInstance(track).show(
                    parentFragmentManager,
                    "add_to_playlist_dialog"
                )
            }
        )
        binding.rvRecommendations.adapter = recommendationAdapter
    }

    private fun setupListeners() {
        binding.tvSeeAllTrending.setOnClickListener {
            if (currentTrendingList.isNotEmpty()) {
                viewModel.globalMusicPlayer.playQueue(currentTrendingList, 0)
                Toast.makeText(requireContext(), "Memutar seluruh trending", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnHeroPlay.setOnClickListener {
            viewModel.heroTrack.value?.let { track ->
                viewModel.playTrack(track, currentTrendingList)
                Toast.makeText(requireContext(), "Memutar: ${track.title}", Toast.LENGTH_SHORT).show()
            }
        }

        binding.ivHeaderSearch.setOnClickListener {
            com.auralis.music.ui.search.SearchBottomSheetDialogFragment.newInstance().show(
                parentFragmentManager,
                "search_dialog"
            )
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Hero Track
                launch {
                    viewModel.heroTrack.collect { track ->
                        if (track != null) {
                            binding.tvHeroTitle.text = track.title
                            binding.tvHeroArtist.text = "${track.artistName} • ${track.genre}"
                            binding.ivHeroBackground.load(track.coverImageUrl) {
                                crossfade(true)
                                placeholder(R.drawable.bg_hero_gradient)
                                error(R.drawable.bg_hero_gradient)
                            }
                        }
                    }
                }

                // Trending Tracks
                launch {
                    viewModel.trendingTracks.collect { resource ->
                        if (resource is Resource.Success) {
                            currentTrendingList = resource.data
                            trendingAdapter.submitList(resource.data)
                        }
                    }
                }

                // Recommendation Tracks
                launch {
                    viewModel.recommendationTracks.collect { resource ->
                        if (resource is Resource.Success) {
                            currentRecommendationList = resource.data
                            recommendationAdapter.submitList(resource.data)
                        }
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
        fun newInstance(): BerandaFragment = BerandaFragment()
    }
}
