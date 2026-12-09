package com.auralis.music.player

import androidx.media3.common.Player
import com.auralis.music.core.model.RepeatMode
import com.auralis.music.core.model.Track
import kotlinx.coroutines.flow.StateFlow

/**
 * Universal contract for media playback across the entire Zellora application.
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
    fun reorderQueue(fromIndex: Int, toIndex: Int)
    fun removeFromQueue(index: Int)
    fun setVolume(volume: Float)
    fun startSleepTimer(minutes: Int)
    fun cancelSleepTimer()
    fun prefetchTracks(tracks: List<Track>) {}
    fun clearPlayback() {}
    fun getMediaSessionPlayer(): Player? = null
    fun release()
}
