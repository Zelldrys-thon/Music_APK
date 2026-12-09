package com.auralis.music.ui.beranda

import android.animation.ObjectAnimator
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
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.databinding.FragmentBerandaBinding
import com.auralis.music.ui.MainActivity
import com.auralis.music.ui.adapter.CategoryChipAdapter
import com.auralis.music.ui.adapter.RecentTrackAdapter
import com.auralis.music.ui.adapter.TrackRowAdapter
import com.auralis.music.ui.common.UiAnimations
import com.auralis.music.ui.playlist.SelectPlaylistBottomSheet
import kotlinx.coroutines.launch
import java.util.Calendar

class BerandaFragment : Fragment() {

    private var _binding: FragmentBerandaBinding? = null
    private val binding get() = _binding!!

    private val viewModel: BerandaViewModel by viewModels {
        val container = (requireActivity().application as AuralisApplication).container
        BerandaViewModel.Factory(
            container.musicRepository,
            container.playlistRepository,
            container.historyRepository,
            container.globalMusicPlayer,
            container.cachedBerandaTracks
        )
    }

    private lateinit var categoryAdapter: CategoryChipAdapter
    private lateinit var recentAdapter: RecentTrackAdapter
    private lateinit var recommendationAdapter: TrackRowAdapter

    private var currentRecentList: List<Track> = emptyList()
    private var currentRecommendationList: List<Track> = emptyList()

    private var recPulse: ObjectAnimator? = null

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

        updateGreeting()
        setupCategoryPills()
        setupRecentRecyclerView()
        setupRecommendationRecyclerView()
        setupListeners()
        observeViewModel()

        UiAnimations.fadeSlideIn(binding.cardHeroFeatured, delayMs = 40L)
    }

    private fun updateGreeting() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        binding.tvGreeting.text = when (hour) {
            in 4..10 -> "Selamat Pagi"
            in 11..14 -> "Selamat Siang"
            in 15..17 -> "Selamat Sore"
            else -> "Selamat Malam"
        }
    }

    private fun setupCategoryPills() {
        categoryAdapter = CategoryChipAdapter(viewModel.categories) { selectedCategory ->
            viewModel.selectCategory(selectedCategory)
            binding.tvSectionTitleDiscovery.text = if (selectedCategory == "Semua") {
                "Rekomendasi Untukmu"
            } else {
                "Rekomendasi $selectedCategory"
            }
        }
        binding.rvCategories.adapter = categoryAdapter
    }

    private fun setupRecentRecyclerView() {
        recentAdapter = RecentTrackAdapter { track ->
            viewModel.playTrack(track, currentRecentList)
            (activity as? MainActivity)?.openNowPlayingPlayer()
        }
        binding.rvRecentlyPlayed.adapter = recentAdapter
    }

    private fun setupRecommendationRecyclerView() {
        recommendationAdapter = TrackRowAdapter(
            onTrackClick = { track ->
                viewModel.playTrack(track, currentRecommendationList)
                (activity as? MainActivity)?.openNowPlayingPlayer()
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
            },
            onArtistClick = { track ->
                if (track.artistName.isNotBlank()) {
                    (activity as? MainActivity)?.openSearchWithQuery(track.artistName)
                }
            }
        )
        binding.rvRecommendations.adapter = recommendationAdapter
    }

    private fun setupListeners() {
        UiAnimations.applyPressFeedback(binding.btnHeroPlay, 0.92f)
        UiAnimations.applyPressFeedback(binding.ivHeaderSearch, 0.92f)

        binding.tvPlayRecent.setOnClickListener {
            if (currentRecentList.isNotEmpty()) {
                viewModel.globalMusicPlayer.playQueue(currentRecentList, 0)
                (activity as? MainActivity)?.openNowPlayingPlayer()
            }
        }

        binding.btnHeroPlay.setOnClickListener {
            viewModel.heroTrack.value?.let { track ->
                val queue = currentRecommendationList.ifEmpty { listOf(track) }
                viewModel.playTrack(track, queue)
                (activity as? MainActivity)?.openNowPlayingPlayer()
            }
        }

        binding.ivHeaderSearch.setOnClickListener {
            (activity as? MainActivity)?.openSearchWithQuery("")
        }

        binding.btnOpenPosterLive.setOnClickListener {
            (activity as? MainActivity)?.openPosterLive()
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.heroTrack.collect { track ->
                        if (track != null) {
                            binding.tvHeroTitle.text = track.displayTitle
                            binding.tvHeroArtist.text = "${track.artistName} • ${track.genre}"
                            binding.tvHeroArtist.setOnClickListener {
                                if (track.artistName.isNotBlank()) {
                                    (activity as? MainActivity)?.openSearchWithQuery(track.artistName)
                                }
                            }
                            binding.ivHeroBackground.load(track.coverImageUrl) {
                                crossfade(true)
                                placeholder(R.drawable.bg_hero_gradient)
                                error(R.drawable.bg_hero_gradient)
                            }
                            UiAnimations.animateArtworkChange(binding.ivHeroBackground)
                        }
                    }
                }

                launch {
                    viewModel.recentHistory.collect { history ->
                        currentRecentList = history
                        if (history.isEmpty()) {
                            binding.sectionRecentlyPlayed.visibility = View.GONE
                        } else {
                            binding.sectionRecentlyPlayed.visibility = View.VISIBLE
                            recentAdapter.submitList(history)
                        }
                    }
                }

                launch {
                    viewModel.recommendationTracks.collect { resource ->
                        when (resource) {
                            is Resource.Loading -> {
                                binding.skeletonRecommendations.visibility = View.VISIBLE
                                binding.rvRecommendations.visibility = View.GONE
                                recPulse?.cancel()
                                recPulse = UiAnimations.startSkeletonPulse(binding.skeletonRecommendations)
                            }
                            is Resource.Success -> {
                                recPulse?.cancel()
                                binding.skeletonRecommendations.visibility = View.GONE
                                binding.rvRecommendations.visibility = View.VISIBLE
                                currentRecommendationList = resource.data
                                recommendationAdapter.submitList(resource.data)
                                viewModel.globalMusicPlayer.prefetchTracks(resource.data.take(4))
                            }
                            is Resource.Error -> {
                                recPulse?.cancel()
                                binding.skeletonRecommendations.visibility = View.GONE
                                binding.rvRecommendations.visibility = View.VISIBLE
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        recPulse?.cancel()
        _binding = null
    }

    companion object {
        fun newInstance(): BerandaFragment = BerandaFragment()
    }
}
