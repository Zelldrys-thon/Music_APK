package com.auralis.music.player

import com.auralis.music.core.model.RepeatMode
import com.auralis.music.core.model.Track
import kotlinx.coroutines.flow.StateFlow

/**
 * Universal contract for media playback across the entire Auralis application.
 */
interface GlobalMusicPlayer {
    val playerState: StateFlow<PlayerState>

    fun playTrack(track: Track, queue: List<Track> = emptyList())
    fun playQueue(tracks: List<Track>, startIndex: Int = 0)
    fun play()
    fun pause()
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipToNext()
    fun skipToPrevious()
    fun setRepeatMode(mode: RepeatMode)
    fun toggleShuffle()
    fun addToQueue(track: Track)
    fun release()
}
