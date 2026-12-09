package com.auralis.music.player

import com.auralis.music.core.model.RepeatMode
import com.auralis.music.core.model.Track

/**
 * Immutable snapshot of the global playback state.
 */
data class PlayerState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isShuffle: Boolean = false,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val volume: Float = 1.0f,
    val audioSessionId: Int = 0,
    val sleepTimerRemainingMs: Long? = null,
    val errorMessage: String? = null
) {
    val hasNext: Boolean
        get() = if (isShuffle) queue.isNotEmpty() else currentIndex < queue.size - 1

    val hasPrevious: Boolean
        get() = currentIndex > 0 || currentPositionMs > 3000L

    val progressFraction: Float
        get() = if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
