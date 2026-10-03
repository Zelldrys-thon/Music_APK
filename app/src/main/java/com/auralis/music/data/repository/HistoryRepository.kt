package com.auralis.music.data.repository

import com.auralis.music.core.model.Track
import kotlinx.coroutines.flow.Flow

interface HistoryRepository {
    fun getRecentHistory(limit: Int = 30): Flow<List<Track>>
    suspend fun recordPlayback(track: Track)
    suspend fun clearHistory()
}
