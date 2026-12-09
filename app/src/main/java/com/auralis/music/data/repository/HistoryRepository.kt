package com.auralis.music.data.repository

import com.auralis.music.core.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.Serializable

@Serializable
data class TrackPlayStat(
    val track: Track,
    val playCount: Int,
    val lastPlayedAt: Long = System.currentTimeMillis()
)

interface HistoryRepository {
    fun getRecentHistory(limit: Int = 30): Flow<List<Track>>
    fun getTrackPlayStatsFlow(): Flow<Map<String, TrackPlayStat>> = flowOf(emptyMap())
    suspend fun recordPlayback(track: Track)
    suspend fun clearHistory()
}
