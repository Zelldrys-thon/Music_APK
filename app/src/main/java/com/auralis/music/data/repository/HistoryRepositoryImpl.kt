package com.auralis.music.data.repository

import com.auralis.music.core.model.Track
import com.auralis.music.data.source.local.dao.HistoryDao
import com.auralis.music.data.source.local.entity.PlaybackHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class HistoryRepositoryImpl(
    private val historyDao: HistoryDao
) : HistoryRepository {

    override fun getRecentHistory(limit: Int): Flow<List<Track>> {
        return historyDao.getRecentHistory(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun recordPlayback(track: Track) {
        historyDao.insertHistory(PlaybackHistoryEntity.fromDomain(track))
        historyDao.pruneOldHistory()
    }

    override suspend fun clearHistory() {
        historyDao.clearHistory()
    }
}
