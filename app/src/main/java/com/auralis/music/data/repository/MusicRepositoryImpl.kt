package com.auralis.music.data.repository

import com.auralis.music.BuildConfig
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.source.local.dao.FavoriteDao
import com.auralis.music.data.source.remote.api.JamendoApiService
import com.auralis.music.data.source.remote.api.MetadataApiService
import com.auralis.music.data.source.remote.dummy.DummyMusicDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class MusicRepositoryImpl(
    private val apiService: JamendoApiService?,
    private val metadataService: MetadataApiService? = null,
    private val favoriteDao: FavoriteDao,
    private val useDummyData: Boolean = BuildConfig.USE_DUMMY_DATA
) : MusicRepository {

    override fun getTrendingTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            if (useDummyData || apiService == null) {
                val dummyTracks = DummyMusicDataSource.getTrendingTracks(limit).map { track ->
                    track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                }
                emit(Resource.Success(dummyTracks))
            } else {
                val response = apiService.getTrendingTracks(
                    clientId = BuildConfig.JAMENDO_CLIENT_ID,
                    limit = limit,
                    order = "popularity_total",
                    include = "musicinfo",
                    audioFormat = "mp32"
                )

                if (response.results.isNotEmpty()) {
                    val tracks = response.results.map { dto ->
                        val domain = dto.toDomain()
                        domain.copy(isFavorite = favoriteDao.isFavorite(domain.id))
                    }
                    emit(Resource.Success(tracks))
                } else {
                    // Fallback to local catalog if empty
                    val fallback = DummyMusicDataSource.getTrendingTracks(limit).map {
                        it.copy(isFavorite = favoriteDao.isFavorite(it.id))
                    }
                    emit(Resource.Success(fallback))
                }
            }
        } catch (e: Exception) {
            // Graceful offline fallback
            val fallbackTracks = DummyMusicDataSource.getTrendingTracks(limit).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(fallbackTracks))
        }
    }

    override fun getDiscoveryTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            if (useDummyData || apiService == null) {
                val dummyTracks = DummyMusicDataSource.getDiscoveryTracks(limit).map { track ->
                    track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                }
                emit(Resource.Success(dummyTracks))
            } else {
                val response = apiService.getDiscoveryTracks(
                    clientId = BuildConfig.JAMENDO_CLIENT_ID,
                    limit = limit,
                    featured = 1,
                    include = "musicinfo",
                    audioFormat = "mp32"
                )

                if (response.results.isNotEmpty()) {
                    val tracks = response.results.map { dto ->
                        val domain = dto.toDomain()
                        domain.copy(isFavorite = favoriteDao.isFavorite(domain.id))
                    }
                    emit(Resource.Success(tracks))
                } else {
                    val fallback = DummyMusicDataSource.getDiscoveryTracks(limit).map {
                        it.copy(isFavorite = favoriteDao.isFavorite(it.id))
                    }
                    emit(Resource.Success(fallback))
                }
            }
        } catch (e: Exception) {
            val fallbackTracks = DummyMusicDataSource.getDiscoveryTracks(limit).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(fallbackTracks))
        }
    }

    override fun getRecommendedTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            if (useDummyData || apiService == null) {
                val dummyTracks = DummyMusicDataSource.getRecommendedTracks(limit).map { track ->
                    track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                }
                emit(Resource.Success(dummyTracks))
            } else {
                val response = apiService.getDiscoveryTracks(
                    clientId = BuildConfig.JAMENDO_CLIENT_ID,
                    limit = limit,
                    featured = 1,
                    include = "musicinfo",
                    audioFormat = "mp32"
                )
                val tracks = response.results.map { dto ->
                    val domain = dto.toDomain()
                    domain.copy(isFavorite = favoriteDao.isFavorite(domain.id))
                }
                emit(Resource.Success(tracks.ifEmpty { DummyMusicDataSource.getRecommendedTracks(limit) }))
            }
        } catch (e: Exception) {
            val fallback = DummyMusicDataSource.getRecommendedTracks(limit).map {
                it.copy(isFavorite = favoriteDao.isFavorite(it.id))
            }
            emit(Resource.Success(fallback))
        }
    }

    override fun getTracksByGenre(genre: String): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            if (genre.isBlank() || genre.equals("Semua", ignoreCase = true)) {
                getTrendingTracks(15).collect { emit(it) }
                return@flow
            }

            if (genre.equals("Trending", ignoreCase = true)) {
                getTrendingTracks(15).collect { emit(it) }
                return@flow
            }

            if (useDummyData || apiService == null) {
                val tracks = DummyMusicDataSource.getTracksByGenre(genre).map { track ->
                    track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                }
                emit(Resource.Success(tracks))
            } else {
                val tagQuery = mapGenreToJamendoTag(genre)
                val response = apiService.getTracksByTag(
                    clientId = BuildConfig.JAMENDO_CLIENT_ID,
                    tags = tagQuery,
                    limit = 15,
                    include = "musicinfo",
                    audioFormat = "mp32"
                )

                if (response.results.isNotEmpty()) {
                    val tracks = response.results.map { dto ->
                        val domain = dto.toDomain()
                        domain.copy(
                            genre = genre,
                            isFavorite = favoriteDao.isFavorite(domain.id)
                        )
                    }
                    emit(Resource.Success(tracks))
                } else {
                    val fallback = DummyMusicDataSource.getTracksByGenre(genre).map {
                        it.copy(isFavorite = favoriteDao.isFavorite(it.id))
                    }
                    emit(Resource.Success(fallback))
                }
            }
        } catch (e: Exception) {
            val fallback = DummyMusicDataSource.getTracksByGenre(genre).map {
                it.copy(isFavorite = favoriteDao.isFavorite(it.id))
            }
            emit(Resource.Success(fallback))
        }
    }

    override fun searchTracks(query: String): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            if (query.isBlank()) {
                getTrendingTracks(15).collect { emit(it) }
                return@flow
            }

            if (useDummyData || apiService == null) {
                val results = DummyMusicDataSource.searchTracks(query).map { track ->
                    track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                }
                emit(Resource.Success(results))
            } else {
                val response = apiService.searchTracks(
                    clientId = BuildConfig.JAMENDO_CLIENT_ID,
                    query = query,
                    limit = 25,
                    include = "musicinfo",
                    audioFormat = "mp32"
                )

                if (response.results.isNotEmpty()) {
                    val tracks = response.results.map { dto ->
                        val domain = dto.toDomain()
                        domain.copy(isFavorite = favoriteDao.isFavorite(domain.id))
                    }
                    emit(Resource.Success(tracks))
                } else {
                    val fallback = DummyMusicDataSource.searchTracks(query).map {
                        it.copy(isFavorite = favoriteDao.isFavorite(it.id))
                    }
                    emit(Resource.Success(fallback))
                }
            }
        } catch (e: Exception) {
            val fallback = DummyMusicDataSource.searchTracks(query).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(fallback))
        }
    }

    override fun getAllTracks(): Flow<Resource<List<Track>>> = flow {
        getTrendingTracks(20).collect { emit(it) }
    }

    override fun getTracksByTag(tag: String, limit: Int): Flow<Resource<List<Track>>> =
        getTracksByGenre(tag)

    override fun getTrackDetails(trackId: String): Flow<Resource<Track>> = flow {
        emit(Resource.Loading)
        try {
            val dummy = DummyMusicDataSource.getTrackById(trackId)
            if (dummy != null) {
                emit(Resource.Success(dummy.copy(isFavorite = favoriteDao.isFavorite(dummy.id))))
                return@flow
            }

            // Real Jamendo track search by ID
            if (apiService != null) {
                val response = apiService.searchTracks(
                    clientId = BuildConfig.JAMENDO_CLIENT_ID,
                    query = trackId,
                    limit = 1,
                    include = "musicinfo",
                    audioFormat = "mp32"
                )
                val first = response.results.firstOrNull()?.toDomain()
                if (first != null) {
                    emit(Resource.Success(first.copy(isFavorite = favoriteDao.isFavorite(first.id))))
                    return@flow
                }
            }

            emit(Resource.Error("Lagu tidak ditemukan"))
        } catch (e: Exception) {
            emit(Resource.Error(e.message ?: "Gagal memuat detail lagu"))
        }
    }

    private fun mapGenreToJamendoTag(genre: String): String {
        return when (genre.lowercase()) {
            "lo-fi chill", "chill", "lofi" -> "chillout"
            "electronic" -> "electronic"
            "synthwave" -> "synthwave"
            "acoustic pop", "pop" -> "pop"
            "rock" -> "rock"
            "neoclassical", "classical" -> "classical"
            else -> genre.lowercase().replace(" ", "+")
        }
    }
}
