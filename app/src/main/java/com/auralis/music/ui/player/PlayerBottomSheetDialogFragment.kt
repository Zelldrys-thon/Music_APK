package com.auralis.music.ui.player

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.model.RepeatMode
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.LayoutPlayerBottomSheetBinding
import com.auralis.music.player.GlobalMusicPlayer
import com.auralis.music.ui.playlist.SelectPlaylistBottomSheet
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

class PlayerBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: LayoutPlayerBottomSheetBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val player: GlobalMusicPlayer by lazy {
        container.globalMusicPlayer
    }

    private var isUserSeeking = false
    private var currentTrack: Track? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = LayoutPlayerBottomSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupControls()
        observePlayerState()
    }

    private fun setupControls() {
        binding.btnCollapsePlayer.setOnClickListener {
            dismiss()
        }

        binding.btnPlayerPlayPause.setOnClickListener {
            player.togglePlayPause()
        }

        binding.btnPlayerNext.setOnClickListener {
            player.skipToNext()
        }

        binding.btnPlayerPrevious.setOnClickListener {
            player.skipToPrevious()
        }

        binding.btnPlayerShuffle.setOnClickListener {
            player.toggleShuffle()
        }

        binding.btnPlayerRepeat.setOnClickListener {
            val nextMode = when (player.playerState.value.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            player.setRepeatMode(nextMode)
        }

        binding.playerSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val duration = player.playerState.value.durationMs
                    if (duration > 0) {
                        val seekPos = (progress.toLong() * duration) / 1000L
                        binding.tvPlayerCurrentTime.text = formatTimeMs(seekPos)
                    }
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                seekBar?.let {
                    val duration = player.playerState.value.durationMs
                    if (duration > 0) {
                        val seekPos = (it.progress.toLong() * duration) / 1000L
                        player.seekTo(seekPos)
                    }
                }
                isUserSeeking = false
            }
        })

        binding.btnPlayerFavorite.setOnClickListener {
            currentTrack?.let { track ->
                lifecycleScope.launch {
                    val isFav = container.playlistRepository.toggleFavorite(track)
                    updateFavoriteIcon(isFav)
                    val msg = if (isFav) "Ditambahkan ke Favorit" else "Dihapus dari Favorit"
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.btnPlayerQueue.setOnClickListener {
            QueueBottomSheetDialogFragment.newInstance().show(
                parentFragmentManager,
                "queue_dialog"
            )
        }

        binding.btnPlayerAddToPlaylist.setOnClickListener {
            currentTrack?.let { track ->
                SelectPlaylistBottomSheet.newInstance(track).show(
                    parentFragmentManager,
                    "select_playlist_dialog"
                )
            }
        }
    }

    private fun observePlayerState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                player.playerState.collect { state ->
                    val track = state.currentTrack
                    currentTrack = track

                    if (track != null) {
                        binding.tvPlayerTrackTitle.text = track.title
                        binding.tvPlayerTrackArtist.text = "${track.artistName} • ${track.genre}"

                        binding.ivPlayerArtwork.load(track.coverImageUrl) {
                            crossfade(true)
                            placeholder(R.drawable.ic_music_note)
                            error(R.drawable.ic_music_note)
                        }

                        // Play/Pause icon
                        val iconRes = if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        binding.btnPlayerPlayPause.setImageResource(iconRes)

                        // Durations
                        binding.tvPlayerTotalTime.text = formatTimeMs(state.durationMs)
                        if (!isUserSeeking) {
                            binding.tvPlayerCurrentTime.text = formatTimeMs(state.currentPositionMs)
                            val progress = if (state.durationMs > 0) {
                                ((state.currentPositionMs * 1000L) / state.durationMs).toInt()
                            } else 0
                            binding.playerSeekBar.progress = progress
                        }

                        // Shuffle state
                        val shuffleColor = if (state.isShuffle) {
                            ContextCompat.getColor(requireContext(), R.color.brand_primary)
                        } else {
                            ContextCompat.getColor(requireContext(), R.color.player_icon_inactive)
                        }
                        binding.btnPlayerShuffle.setColorFilter(shuffleColor)

                        // Repeat mode state
                        when (state.repeatMode) {
                            RepeatMode.OFF -> {
                                binding.btnPlayerRepeat.setImageResource(R.drawable.ic_repeat)
                                binding.btnPlayerRepeat.setColorFilter(
                                    ContextCompat.getColor(requireContext(), R.color.player_icon_inactive)
                                )
                            }
                            RepeatMode.ALL -> {
                                binding.btnPlayerRepeat.setImageResource(R.drawable.ic_repeat)
                                binding.btnPlayerRepeat.setColorFilter(
                                    ContextCompat.getColor(requireContext(), R.color.brand_primary)
                                )
                            }
                            RepeatMode.ONE -> {
                                binding.btnPlayerRepeat.setImageResource(R.drawable.ic_repeat_one)
                                binding.btnPlayerRepeat.setColorFilter(
                                    ContextCompat.getColor(requireContext(), R.color.brand_primary)
                                )
                            }
                        }

                        // Check favorite state for this track
                        checkFavoriteStatus(track.id)

                        // If error / restriction message is present, inform user
                        state.errorMessage?.let { errorMsg ->
                            if (lastShownErrorMessage != errorMsg) {
                                lastShownErrorMessage = errorMsg
                                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        dismiss()
                    }
                }
            }
        }
    }

    private var lastShownErrorMessage: String? = null
    private var favoriteJob: kotlinx.coroutines.Job? = null
    private var currentObservingTrackId: String? = null

    private fun checkFavoriteStatus(trackId: String) {
        if (currentObservingTrackId == trackId) return
        currentObservingTrackId = trackId
        favoriteJob?.cancel()
        favoriteJob = viewLifecycleOwner.lifecycleScope.launch {
            container.playlistRepository.isFavorite(trackId).collect { isFav ->
                if (_binding != null) {
                    updateFavoriteIcon(isFav)
                }
            }
        }
    }

    private fun updateFavoriteIcon(isFavorite: Boolean) {
        val icon = if (isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
        binding.btnPlayerFavorite.setImageResource(icon)
    }

    private fun formatTimeMs(timeMs: Long): String {
        val totalSeconds = (timeMs / 1000).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): PlayerBottomSheetDialogFragment = PlayerBottomSheetDialogFragment()
    }
}
