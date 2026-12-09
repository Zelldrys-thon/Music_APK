package com.auralis.music.ui.player

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.model.RepeatMode
import com.auralis.music.core.model.Track
import com.auralis.music.data.repository.LyricLine
import com.auralis.music.data.repository.LyricsResult
import com.auralis.music.databinding.LayoutPlayerBottomSheetBinding
import com.auralis.music.player.AudioVisualizerEngine
import com.auralis.music.player.GlobalMusicPlayer
import com.auralis.music.ui.adapter.LyricsAdapter
import com.auralis.music.ui.common.ArtworkPalette
import com.auralis.music.ui.common.ArtworkPaletteExtractor
import com.auralis.music.ui.common.UiAnimations
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import com.auralis.music.ui.playlist.SelectPlaylistBottomSheet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class PlayerBottomSheetDialogFragment : ZelloraBottomSheetDialogFragment() {

    override val expandFullHeight: Boolean = true

    private var _binding: LayoutPlayerBottomSheetBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val player: GlobalMusicPlayer by lazy {
        container.globalMusicPlayer
    }

    private var visualizerEngine: AudioVisualizerEngine? = null
    private lateinit var lyricsAdapter: LyricsAdapter

    private var isUserSeeking = false
    private var isUserAdjustingVolume = false
    private var isVinylMode = false
    private var isLyricsVisible = false

    private var currentTrack: Track? = null
    private var lastVisualTrackId: String? = null
    private var lastShownErrorMessage: String? = null
    private var currentPalette: ArtworkPalette = ArtworkPalette.DEFAULT

    private var vinylAnimator: ObjectAnimator? = null
    private var favoriteJob: Job? = null
    private var lyricsJob: Job? = null
    private var currentObservingTrackId: String? = null
    private var currentLyricsLines: List<LyricLine> = emptyList()
    private var currentLyricsSynced: Boolean = false

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val state = player.playerState.value
            visualizerEngine?.attach(state.audioSessionId, state.isPlaying)
            updateVisualizerPermissionUi()
        } else {
            Toast.makeText(
                requireContext(),
                "Izin audio diperlukan untuk membaca spektrum frekuensi asli",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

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

        visualizerEngine = AudioVisualizerEngine(requireContext().applicationContext)
        setupLyricsRecyclerView()
        setupControls()
        updateVisualizerPermissionUi()
        observePlayerState()
        observeVisualizerBands()
    }

    private fun setupLyricsRecyclerView() {
        lyricsAdapter = LyricsAdapter { clickedLine ->
            if (currentLyricsSynced) {
                player.seekTo(clickedLine.timeMs)
            }
        }
        binding.rvLyrics.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = lyricsAdapter
        }
    }

    private fun setupControls() {
        UiAnimations.applyPressFeedback(binding.btnPlayerPlayPause, 0.92f)

        binding.btnCollapsePlayer.setOnClickListener {
            animateExitAndDismiss()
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

        binding.btnPlayerVinyl.setOnClickListener {
            isVinylMode = !isVinylMode
            if (isLyricsVisible && isVinylMode) {
                isLyricsVisible = false
            }
            updateStageVisibility()
        }

        binding.btnPlayerLyrics.setOnClickListener {
            isLyricsVisible = !isLyricsVisible
            updateStageVisibility()
            if (isLyricsVisible) {
                currentTrack?.let { loadLyricsForTrack(it) }
            }
        }

        binding.btnPlayerMoreMenu.setOnClickListener { anchor ->
            val popup = PopupMenu(anchor.context, anchor)
            popup.menu.add(0, 1, 0, "Antrean Putar")
            popup.menu.add(0, 2, 1, "Simpan ke Playlist")
            popup.menu.add(0, 3, 2, "Sleep Timer")
            popup.menu.add(0, 4, 3, if (isVinylMode) "Matikan Vinyl Mode" else "Aktifkan Vinyl Mode")
            popup.menu.add(0, 5, 4, if (isLyricsVisible) "Tutup Lirik" else "Tampilkan Lirik")

            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> QueueBottomSheetDialogFragment.newInstance().show(parentFragmentManager, "queue_dialog")
                    2 -> currentTrack?.let {
                        SelectPlaylistBottomSheet.newInstance(it).show(parentFragmentManager, "select_playlist_dialog")
                    }
                    3 -> showSleepTimerDialog()
                    4 -> {
                        isVinylMode = !isVinylMode
                        if (isVinylMode) isLyricsVisible = false
                        updateStageVisibility()
                    }
                    5 -> {
                        isLyricsVisible = !isLyricsVisible
                        updateStageVisibility()
                        if (isLyricsVisible) currentTrack?.let { loadLyricsForTrack(it) }
                    }
                }
                true
            }
            popup.show()
        }

        binding.tvPlayerNextUp.setOnClickListener {
            QueueBottomSheetDialogFragment.newInstance().show(
                parentFragmentManager,
                "queue_dialog"
            )
        }

        binding.btnEnableVisualizer.setOnClickListener {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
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

        binding.playerVolumeSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    player.setVolume(progress / 100f)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserAdjustingVolume = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isUserAdjustingVolume = false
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
    }

    private fun updateStageVisibility() {
        binding.layoutLyricsPanel.visibility = if (isLyricsVisible) View.VISIBLE else View.GONE
        binding.layoutVinylDisc.visibility = if (!isLyricsVisible && isVinylMode) View.VISIBLE else View.GONE

        // When Vinyl or Lyrics is shown, gently blur full-bleed background artwork (API 31+) or dim it
        val showOverlayStage = isLyricsVisible || isVinylMode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.ivPlayerArtwork.setRenderEffect(
                if (showOverlayStage) RenderEffect.createBlurEffect(42f, 42f, Shader.TileMode.CLAMP)
                else null
            )
        }
        binding.viewPlayerScrim.setBackgroundColor(
            if (showOverlayStage) Color.parseColor("#88090910") else Color.parseColor("#2E090910")
        )

        val activeTint = currentPalette.accentColor
        val inactiveTint = Color.WHITE
        binding.btnPlayerVinyl.setColorFilter(if (isVinylMode && !isLyricsVisible) activeTint else inactiveTint)
        binding.btnPlayerLyrics.setColorFilter(if (isLyricsVisible) activeTint else inactiveTint)

        updateVinylRotation(player.playerState.value.isPlaying)
    }

    private fun updateVinylRotation(isPlaying: Boolean) {
        if (!isVinylMode || isLyricsVisible || UiAnimations.isReducedMotion(requireContext())) {
            vinylAnimator?.pause()
            return
        }
        if (vinylAnimator == null) {
            vinylAnimator = ObjectAnimator.ofFloat(binding.layoutVinylDisc, View.ROTATION, 0f, 360f).apply {
                duration = 9000L
                repeatCount = ObjectAnimator.INFINITE
                interpolator = LinearInterpolator()
            }
        }
        if (isPlaying) {
            if (vinylAnimator?.isStarted == true) {
                vinylAnimator?.resume()
            } else {
                vinylAnimator?.start()
            }
        } else {
            vinylAnimator?.pause()
        }
    }

    private fun showSleepTimerDialog() {
        val options = arrayOf("15 menit", "30 menit", "45 menit", "60 menit", "Matikan Timer")
        val minutes = intArrayOf(15, 30, 45, 60, 0)
        AlertDialog.Builder(requireContext(), R.style.Theme_Auralis_AlertDialog)
            .setTitle("Sleep Timer")
            .setItems(options) { _, which ->
                val mins = minutes[which]
                if (mins > 0) {
                    player.startSleepTimer(mins)
                    Toast.makeText(requireContext(), "Timer diatur ke $mins menit", Toast.LENGTH_SHORT).show()
                } else {
                    player.cancelSleepTimer()
                    Toast.makeText(requireContext(), "Sleep timer dimatikan", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun updateVisualizerPermissionUi() {
        val granted = visualizerEngine?.hasPermission() == true
        binding.btnEnableVisualizer.visibility = if (granted) View.GONE else View.VISIBLE
        if (!granted) {
            binding.audioSpectrumView.reset()
        }
    }

    private fun observeVisualizerBands() {
        val engine = visualizerEngine ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                engine.bands.collect { bands ->
                    binding.audioSpectrumView.updateBands(bands)
                }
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
                        binding.tvPlayerTrackTitle.text = track.displayTitle
                        binding.tvPlayerTrackArtist.text = track.artistName
                        binding.tvPlayerTrackArtist.setOnClickListener {
                            if (track.artistName.isNotBlank()) {
                                val host = activity as? com.auralis.music.ui.MainActivity
                                dismissAllowingStateLoss()
                                host?.openSearchWithQuery(track.artistName)
                            }
                        }

                        // Next track footer inside glass card
                        val nextIdx = state.currentIndex + 1
                        val nextTrack = if (nextIdx in state.queue.indices) state.queue[nextIdx] else null
                        binding.tvPlayerNextUp.text = if (nextTrack != null) {
                            "Next: ${nextTrack.displayTitle} (${nextTrack.artistName})"
                        } else {
                            "Ketuk untuk lihat antrean (${state.queue.size} lagu)"
                        }

                        if (lastVisualTrackId != track.id) {
                            lastVisualTrackId = track.id
                            binding.ivPlayerArtwork.load(track.coverImageUrl) {
                                crossfade(true)
                                placeholder(R.drawable.ic_music_note)
                                error(R.drawable.ic_music_note)
                            }
                            binding.ivVinylArtwork.load(track.coverImageUrl) {
                                crossfade(true)
                                placeholder(R.drawable.ic_music_note)
                                error(R.drawable.ic_music_note)
                            }
                            UiAnimations.animateArtworkChange(binding.ivPlayerArtwork)
                            applyDynamicAtmosphere(track.coverImageUrl)
                            if (isLyricsVisible) {
                                loadLyricsForTrack(track)
                            } else {
                                currentLyricsLines = emptyList()
                            }
                        }

                        val iconRes = if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        binding.btnPlayerPlayPause.setImageResource(iconRes)
                        updateVinylRotation(state.isPlaying)

                        visualizerEngine?.attach(state.audioSessionId, state.isPlaying)

                        binding.tvPlayerTotalTime.text = formatTimeMs(state.durationMs)
                        if (!isUserSeeking) {
                            binding.tvPlayerCurrentTime.text = formatTimeMs(state.currentPositionMs)
                            val progress = if (state.durationMs > 0) {
                                ((state.currentPositionMs * 1000L) / state.durationMs).toInt()
                            } else 0
                            binding.playerSeekBar.progress = progress
                        }

                        if (!isUserAdjustingVolume) {
                            binding.playerVolumeSeekBar.progress = (state.volume * 100).toInt()
                        }

                        updateSyncedLyricsPosition(state.currentPositionMs)
                        updateSleepTimerUi(state.sleepTimerRemainingMs)
                        updateShuffleAndRepeatUi(state.isShuffle, state.repeatMode)
                        checkFavoriteStatus(track.id)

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

    private fun applyDynamicAtmosphere(coverUrl: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val newPalette = ArtworkPaletteExtractor.extract(requireContext(), coverUrl)
            if (_binding == null) return@launch

            val oldPalette = currentPalette
            currentPalette = newPalette

            val reduced = UiAnimations.isReducedMotion(requireContext())
            if (reduced) {
                applyPaletteImmediate(newPalette)
            } else {
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 320L
                    addUpdateListener { anim ->
                        if (_binding == null) return@addUpdateListener
                        val f = anim.animatedFraction
                        val blended = ArtworkPalette(
                            accentColor = ColorUtils.blendARGB(oldPalette.accentColor, newPalette.accentColor, f),
                            ambientStart = ColorUtils.blendARGB(oldPalette.ambientStart, newPalette.ambientStart, f),
                            ambientMid = ColorUtils.blendARGB(oldPalette.ambientMid, newPalette.ambientMid, f),
                            ambientEnd = newPalette.ambientEnd,
                            onAccentColor = newPalette.onAccentColor
                        )
                        applyPaletteImmediate(blended)
                    }
                    start()
                }
            }
        }
    }

    private fun applyPaletteImmediate(palette: ArtworkPalette) {
        val bottomScrim = GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(
                ColorUtils.setAlphaComponent(palette.ambientStart, 225),
                ColorUtils.setAlphaComponent(palette.ambientMid, 120),
                Color.TRANSPARENT
            )
        )
        binding.viewPlayerBottomScrim.background = bottomScrim
        binding.playerSeekBar.progressTintList = ColorStateList.valueOf(palette.accentColor)
        binding.playerSeekBar.thumbTintList = ColorStateList.valueOf(Color.WHITE)
        binding.audioSpectrumView.setAccentColor(palette.accentColor)
        lyricsAdapter.setAccentColor(palette.accentColor)
        updateStageVisibility()
    }

    private fun updateSleepTimerUi(remainingMs: Long?) {
        if (remainingMs != null && remainingMs > 0L) {
            binding.tvTimerBadge.visibility = View.VISIBLE
            binding.tvTimerBadge.text = "Timer ${formatTimeMs(remainingMs)}"
        } else {
            binding.tvTimerBadge.visibility = View.GONE
        }
    }

    private fun updateShuffleAndRepeatUi(isShuffle: Boolean, repeatMode: RepeatMode) {
        val activeColor = currentPalette.accentColor
        val inactiveColor = ContextCompat.getColor(requireContext(), R.color.text_secondary)

        binding.btnPlayerShuffle.setColorFilter(if (isShuffle) activeColor else inactiveColor)

        when (repeatMode) {
            RepeatMode.OFF -> {
                binding.btnPlayerRepeat.setImageResource(R.drawable.ic_repeat)
                binding.btnPlayerRepeat.setColorFilter(inactiveColor)
            }
            RepeatMode.ALL -> {
                binding.btnPlayerRepeat.setImageResource(R.drawable.ic_repeat)
                binding.btnPlayerRepeat.setColorFilter(activeColor)
            }
            RepeatMode.ONE -> {
                binding.btnPlayerRepeat.setImageResource(R.drawable.ic_repeat_one)
                binding.btnPlayerRepeat.setColorFilter(activeColor)
            }
        }
    }

    private fun loadLyricsForTrack(track: Track) {
        lyricsJob?.cancel()
        lyricsJob = viewLifecycleOwner.lifecycleScope.launch {
            binding.pbLyricsLoading.visibility = View.VISIBLE
            binding.rvLyrics.visibility = View.GONE
            binding.tvLyricsEmpty.visibility = View.GONE

            when (val res = container.lyricsRepository.getLyrics(track)) {
                is LyricsResult.Available -> {
                    if (_binding == null) return@launch
                    binding.pbLyricsLoading.visibility = View.GONE
                    binding.rvLyrics.visibility = View.VISIBLE
                    currentLyricsLines = res.lines
                    currentLyricsSynced = res.isSynced
                    lyricsAdapter.submitLyrics(res.lines, res.isSynced)
                    updateSyncedLyricsPosition(player.playerState.value.currentPositionMs)
                }
                is LyricsResult.NotFound -> {
                    if (_binding == null) return@launch
                    binding.pbLyricsLoading.visibility = View.GONE
                    binding.tvLyricsEmpty.visibility = View.VISIBLE
                    currentLyricsLines = emptyList()
                    currentLyricsSynced = false
                }
            }
        }
    }

    private fun updateSyncedLyricsPosition(positionMs: Long) {
        if (!isLyricsVisible || !currentLyricsSynced || currentLyricsLines.isEmpty()) return
        val activeIdx = currentLyricsLines.indexOfLast { it.timeMs <= positionMs }
        if (activeIdx >= 0 && lyricsAdapter.updateActiveIndex(activeIdx)) {
            binding.rvLyrics.smoothScrollToPosition(activeIdx)
        }
    }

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
        val totalSeconds = (timeMs / 1000).toInt().coerceAtLeast(0)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }

    override fun onExitAnimationFinished() {
        (activity as? com.auralis.music.ui.MainActivity)?.animateMiniPlayerReveal()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        vinylAnimator?.cancel()
        vinylAnimator = null
        visualizerEngine?.stop()
        visualizerEngine = null
        _binding = null
    }

    companion object {
        fun newInstance(): PlayerBottomSheetDialogFragment = PlayerBottomSheetDialogFragment()
    }
}
