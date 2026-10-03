package com.auralis.music.data.repository

import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.source.local.dao.FavoriteDao
import com.auralis.music.data.source.remote.ytm.YouTubeMusicClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Repository implementation backed by YouTube Music catalog.
 * Provides Indonesian and International song discovery, search, and metadata.
 */
class YouTubeMusicRepositoryImpl(
    private val youTubeMusicClient: YouTubeMusicClient,
    private val favoriteDao: FavoriteDao
) : MusicRepository {

    override fun getTrendingTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            var tracks = youTubeMusicClient.getHomeBrowse()
            if (tracks.isEmpty()) {
                tracks = youTubeMusicClient.searchTracks("Lagu Populer Indonesia")
            }
            val mapped = tracks.take(limit).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(mapped))
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat tren YouTube Music: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }

    override fun getDiscoveryTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            val tracks = youTubeMusicClient.searchTracks("Lagu Hits Terbaru")
            val mapped = tracks.take(limit).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(mapped))
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat discovery: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }

    override fun getRecommendedTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            val tracks = youTubeMusicClient.searchTracks("Rekomendasi Lagu Terbaik")
            val mapped = tracks.take(limit).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(mapped))
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat rekomendasi: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }

    override fun searchTracks(query: String): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            val tracks = youTubeMusicClient.searchTracks(query)
            val mapped = tracks.map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(mapped))
        } catch (e: Exception) {
            emit(Resource.Error("Pencarian gagal: ${e.localizedMessage ?: "Periksa koneksi internet"}"))
        }
    }

    override fun getTracksByTag(tag: String, limit: Int): Flow<Resource<List<Track>>> {
        return getTracksByGenre(tag)
    }

    override fun getTracksByGenre(genre: String): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            val tracks = if (genre.equals("Semua", ignoreCase = true) || genre.isBlank()) {
                val home = youTubeMusicClient.getHomeBrowse()
                if (home.isNotEmpty()) home else youTubeMusicClient.searchTracks("Lagu Populer Indonesia")
            } else {
                youTubeMusicClient.searchTracks("$genre Music")
            }
            val mapped = tracks.map { track ->
                track.copy(genre = genre, isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(mapped))
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat kategori $genre: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }

    override fun getAllTracks(): Flow<Resource<List<Track>>> {
        return getTrendingTracks(30)
    }

    override fun getTrackDetails(trackId: String): Flow<Resource<Track>> = flow {
        emit(Resource.Loading)
        try {
            val results = youTubeMusicClient.searchTracks(trackId)
            val track = results.firstOrNull { it.id == trackId } ?: results.firstOrNull()
            if (track != null) {
                emit(Resource.Success(track.copy(isFavorite = favoriteDao.isFavorite(track.id))))
            } else {
                emit(Resource.Error("Lagu tidak ditemukan."))
            }
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat detail lagu: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }
}
