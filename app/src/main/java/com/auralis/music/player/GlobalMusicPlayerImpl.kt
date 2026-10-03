package com.auralis.music.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.auralis.music.core.model.RepeatMode
import com.auralis.music.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GlobalMusicPlayerImpl(
    context: Context,
    private val playbackProvider: PlaybackProvider = DefaultPlaybackProvider(),
    private val onTrackStarted: ((Track) -> Unit)? = null
) : GlobalMusicPlayer {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var progressJob: Job? = null

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playerState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressTracker()
            } else {
                stopProgressTracker()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _playerState.update { it.copy(isBuffering = true) }
                }
                Player.STATE_READY -> {
                    _playerState.update {
                        it.copy(
                            isBuffering = false,
                            durationMs = exoPlayer.duration.coerceAtLeast(0L),
                            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        )
                    }
                }
                Player.STATE_ENDED -> {
                    handleTrackEnded()
                }
                Player.STATE_IDLE -> {
                    _playerState.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _playerState.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = "Pemutaran gagal: ${error.localizedMessage ?: "Format tidak didukung"}"
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    override fun playTrack(track: Track, queue: List<Track>) {
        val updatedQueue = if (queue.isNotEmpty()) queue else listOf(track)
        val index = updatedQueue.indexOfFirst { it.id == track.id }.let { if (it == -1) 0 else it }

        _playerState.update {
            it.copy(
                currentTrack = track,
                queue = updatedQueue,
                currentIndex = index,
                errorMessage = null
            )
        }

        playCurrentIndex()
    }

    override fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val validIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val selectedTrack = tracks[validIndex]

        _playerState.update {
            it.copy(
                currentTrack = selectedTrack,
                queue = tracks,
                currentIndex = validIndex,
                errorMessage = null
            )
        }

        playCurrentIndex()
    }

    private fun playCurrentIndex() {
        val state = _playerState.value
        val track = state.currentTrack ?: return

        applicationScope.launch {
            _playerState.update { it.copy(isBuffering = true, errorMessage = null) }
            val streamResult = playbackProvider.resolveStream(track)
            when (streamResult) {
                is PlaybackStreamResult.Available -> {
                    try {
                        val mediaItem = MediaItem.fromUri(streamResult.streamUrl)
                        exoPlayer.setMediaItem(mediaItem)
                        exoPlayer.prepare()
                        exoPlayer.play()
                        _playerState.update { it.copy(isBuffering = false) }
                        onTrackStarted?.invoke(track)
                    } catch (e: Exception) {
                        _playerState.update {
                            it.copy(
                                isBuffering = false,
                                isPlaying = false,
                                errorMessage = "Gagal memutar audio: ${e.localizedMessage ?: "Format tidak didukung"}"
                            )
                        }
                    }
                }
                is PlaybackStreamResult.Restricted -> {
                    _playerState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            errorMessage = streamResult.reason
                        )
                    }
                }
                is PlaybackStreamResult.Error -> {
                    _playerState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            errorMessage = streamResult.message
                        )
                    }
                }
            }
        }
    }

    override fun play() {
        exoPlayer.play()
    }

    override fun pause() {
        exoPlayer.pause()
    }

    override fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    override fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        _playerState.update { it.copy(currentPositionMs = positionMs) }
    }

    override fun skipToNext() {
        val state = _playerState.value
        if (state.queue.isEmpty()) return

        val nextIndex = if (state.isShuffle) {
            state.queue.indices.random()
        } else {
            state.currentIndex + 1
        }

        if (nextIndex in state.queue.indices) {
            val nextTrack = state.queue[nextIndex]
            _playerState.update {
                it.copy(
                    currentTrack = nextTrack,
                    currentIndex = nextIndex,
                    errorMessage = null
                )
            }
            playCurrentIndex()
        } else if (state.repeatMode == RepeatMode.ALL && state.queue.isNotEmpty()) {
            val firstTrack = state.queue[0]
            _playerState.update {
                it.copy(
                    currentTrack = firstTrack,
                    currentIndex = 0,
                    errorMessage = null
                )
            }
            playCurrentIndex()
        }
    }

    override fun skipToPrevious() {
        val state = _playerState.value
        if (exoPlayer.currentPosition > 3000L) {
            seekTo(0L)
            return
        }

        if (state.queue.isEmpty()) return
        val prevIndex = state.currentIndex - 1
        if (prevIndex in state.queue.indices) {
            val prevTrack = state.queue[prevIndex]
            _playerState.update {
                it.copy(
                    currentTrack = prevTrack,
                    currentIndex = prevIndex,
                    errorMessage = null
                )
            }
            playCurrentIndex()
        } else {
            seekTo(0L)
        }
    }

    override fun setRepeatMode(mode: RepeatMode) {
        _playerState.update { it.copy(repeatMode = mode) }
    }

    override fun toggleShuffle() {
        _playerState.update { it.copy(isShuffle = !it.isShuffle) }
    }

    override fun addToQueue(track: Track) {
        _playerState.update { current ->
            current.copy(queue = current.queue + track)
        }
    }

    private fun handleTrackEnded() {
        when (_playerState.value.repeatMode) {
            RepeatMode.ONE -> {
                seekTo(0L)
                play()
            }
            RepeatMode.ALL -> {
                skipToNext()
            }
            RepeatMode.OFF -> {
                val state = _playerState.value
                if (state.currentIndex < state.queue.size - 1) {
                    skipToNext()
                } else {
                    _playerState.update { it.copy(isPlaying = false, currentPositionMs = it.durationMs) }
                }
            }
        }
    }

    private fun startProgressTracker() {
        stopProgressTracker()
        progressJob = applicationScope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    _playerState.update {
                        it.copy(
                            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                            durationMs = exoPlayer.duration.coerceAtLeast(0L)
                        )
                    }
                }
                delay(500)
            }
        }
    }

    private fun stopProgressTracker() {
        progressJob?.cancel()
        progressJob = null
    }

    override fun release() {
        stopProgressTracker()
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }
}
