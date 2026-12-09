package com.auralis.music.data.repository

import android.content.Context
import com.auralis.music.core.model.Track
import com.auralis.music.data.source.local.dao.HistoryDao
import com.auralis.music.data.source.local.entity.PlaybackHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class HistoryRepositoryImpl(
    private val historyDao: HistoryDao,
    context: Context
) : HistoryRepository {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val statsLock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _playStatsFlow = MutableStateFlow<Map<String, TrackPlayStat>>(loadStatsFromPrefs())
    private var seededFromDb = false

    init {
        ioScope.launch {
            ensureSeededFromDb()
        }
    }

    override fun getRecentHistory(limit: Int): Flow<List<Track>> {
        return historyDao.getRecentHistory(limit * 3).map { entities ->
            entities.map { it.toDomain() }
                .distinctBy { it.id }
                .filter { ProviderMusicRepositoryImpl.isIndividualArtistTrack(it) }
                .take(limit)
        }
    }

    override fun getTrackPlayStatsFlow(): Flow<Map<String, TrackPlayStat>> {
        return _playStatsFlow.asStateFlow()
    }

    override suspend fun recordPlayback(track: Track) {
        ensureSeededFromDb()
        historyDao.insertHistory(PlaybackHistoryEntity.fromDomain(track))
        historyDao.pruneOldHistory()

        val updatedMap = synchronized(statsLock) {
            val current = _playStatsFlow.value.toMutableMap()
            val prev = current[track.id]
            val newCount = (prev?.playCount ?: 0) + 1
            current[track.id] = TrackPlayStat(
                track = track,
                playCount = newCount,
                lastPlayedAt = System.currentTimeMillis()
            )
            saveStatsToPrefsLocked(current)
            current.toMap()
        }
        _playStatsFlow.value = updatedMap
    }

    override suspend fun clearHistory() {
        historyDao.clearHistory()
        synchronized(statsLock) {
            prefs.edit().remove(KEY_STATS_JSON).apply()
        }
        _playStatsFlow.value = emptyMap()
    }

    private suspend fun ensureSeededFromDb() {
        if (seededFromDb) return
        seededFromDb = true
        try {
            val existingRows = historyDao.getRecentHistory(100).first()
            if (existingRows.isEmpty()) return
            val merged = synchronized(statsLock) {
                val current = _playStatsFlow.value.toMutableMap()
                if (current.isEmpty()) {
                    existingRows.groupBy { it.trackId }.forEach { (trackId, entries) ->
                        val latest = entries.first()
                        current[trackId] = TrackPlayStat(
                            track = latest.toDomain(),
                            playCount = entries.size,
                            lastPlayedAt = latest.playedAt
                        )
                    }
                    saveStatsToPrefsLocked(current)
                }
                current.toMap()
            }
            _playStatsFlow.value = merged
        } catch (_: Exception) {
        }
    }

    private fun loadStatsFromPrefs(): Map<String, TrackPlayStat> {
        val raw = prefs.getString(KEY_STATS_JSON, null) ?: return emptyMap()
        return try {
            json.decodeFromString<Map<String, TrackPlayStat>>(raw)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveStatsToPrefsLocked(stats: Map<String, TrackPlayStat>) {
        try {
            prefs.edit().putString(KEY_STATS_JSON, json.encodeToString(stats)).apply()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val PREFS_NAME = "zellora_play_stats"
        private const val KEY_STATS_JSON = "stats_json"
    }
}
