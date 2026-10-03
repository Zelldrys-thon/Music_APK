package com.auralis.music.data.repository

import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import kotlinx.coroutines.flow.Flow

interface MusicRepository {
    fun getTrendingTracks(limit: Int = 10): Flow<Resource<List<Track>>>
    fun getDiscoveryTracks(limit: Int = 10): Flow<Resource<List<Track>>>
    fun getRecommendedTracks(limit: Int = 10): Flow<Resource<List<Track>>>
    fun searchTracks(query: String): Flow<Resource<List<Track>>>
    fun getTracksByTag(tag: String, limit: Int = 10): Flow<Resource<List<Track>>>
    fun getTracksByGenre(genre: String): Flow<Resource<List<Track>>>
    fun getAllTracks(): Flow<Resource<List<Track>>>
    fun getTrackDetails(trackId: String): Flow<Resource<Track>>
}
