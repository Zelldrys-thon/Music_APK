package com.auralis.music.data.repository

import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.provider.MusicProvider
import com.auralis.music.data.source.local.dao.FavoriteDao
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Implementasi MusicRepository yang bersumber dari abstraksi modular MusicProvider.
 * Memastikan section Beranda menampilkan lagu individual dari artis aslinya,
 * bukan video kompilasi/playlist berdurasi panjang dari re-uploader.
 */
class ProviderMusicRepositoryImpl(
    private val musicProvider: MusicProvider,
    private val favoriteDao: FavoriteDao,
    private val fallbackProvider: MusicProvider? = null
) : MusicRepository {

    override fun searchTracks(query: String): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                getTrendingTracks(15).collect { emit(it) }
                return@flow
            }

            if (isSpotifyInput(trimmed) && fallbackProvider != null) {
                try {
                    val spotifyTracks = fallbackProvider.search(trimmed)
                    if (spotifyTracks.isNotEmpty()) {
                        val mapped = spotifyTracks.map { track ->
                            track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                        }
                        emit(Resource.Success(mapped))
                        return@flow
                    }
                } catch (_: Exception) {}
            }

            val tracks = musicProvider.search(trimmed)
            if (tracks.isNotEmpty()) {
                val allowCompilations = trimmed.contains("album", ignoreCase = true) ||
                    trimmed.contains("playlist", ignoreCase = true) ||
                    trimmed.contains("kompilasi", ignoreCase = true)
                val filtered = if (allowCompilations) tracks else tracks.filter { isIndividualArtistTrack(it) }
                val finalTracks = filtered.ifEmpty { tracks }
                val mapped = finalTracks.map { track ->
                    track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                }
                emit(Resource.Success(mapped))
                return@flow
            }

            if (fallbackProvider != null) {
                try {
                    val fallbackTracks = fallbackProvider.search(trimmed)
                    if (fallbackTracks.isNotEmpty()) {
                        val mapped = fallbackTracks.map { track ->
                            track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                        }
                        emit(Resource.Success(mapped))
                        return@flow
                    }
                } catch (_: Exception) {}
            }

            emit(Resource.Success(emptyList()))
        } catch (e: Exception) {
            if (fallbackProvider != null) {
                try {
                    val fallbackTracks = fallbackProvider.search(query.trim())
                    if (fallbackTracks.isNotEmpty()) {
                        val mapped = fallbackTracks.map { track ->
                            track.copy(isFavorite = favoriteDao.isFavorite(track.id))
                        }
                        emit(Resource.Success(mapped))
                        return@flow
                    }
                } catch (_: Exception) {}
            }
            emit(Resource.Error("Pencarian gagal: ${e.localizedMessage ?: "Periksa koneksi internet"}"))
        }
    }

    override fun getTrendingTracks(limit: Int): Flow<Resource<List<Track>>> {
        val artistQueries = listOf(
            "Tulus Official Audio",
            "Bernadya Official Music",
            "Hindia Official",
            "Mahalini Official",
            "Nadin Amizah Official"
        )
        return streamIndividualTracksFromQueries(
            queries = artistQueries,
            perQueryLimit = 4,
            genreLabel = "Pop Indonesia",
            maxTotal = limit,
            sortByMostListened = true
        )
    }

    override fun getDiscoveryTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            val artistQueries = listOf(
                "Tiara Andini Official",
                "Sal Priadi Official",
                "Rizky Febian Official",
                "Yura Yunita Official"
            )
            val collected = fetchIndividualTracksFromQueries(
                queries = artistQueries,
                perQueryLimit = 4,
                genreLabel = "Pop Indonesia",
                sortByMostListened = true
            )
            val mapped = collected.take(limit).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }.sortedByDescending { it.playCount }
            emit(Resource.Success(mapped))
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat discovery: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }

    override fun getRecommendedTracks(limit: Int): Flow<Resource<List<Track>>> = flow {
        emit(Resource.Loading)
        try {
            val artistQueries = listOf(
                "Pamungkas Official Audio",
                "Reality Club Official",
                "Sheila On 7 Official",
                "Raisa Official",
                "Fourtwnty Official"
            )
            val collected = fetchIndividualTracksFromQueries(artistQueries, perQueryLimit = 3, genreLabel = "Musik Indonesia")
            val mapped = collected.take(limit).map { track ->
                track.copy(isFavorite = favoriteDao.isFavorite(track.id))
            }
            emit(Resource.Success(mapped))
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat rekomendasi: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }

    override fun getTracksByGenre(genre: String): Flow<Resource<List<Track>>> {
        if (genre.equals("Semua", ignoreCase = true) || genre.isBlank()) {
            val queries = listOf(
                "Tulus Official Audio",
                "Sheila On 7 Official",
                "Bernadya Official Audio",
                "Mahalini Official",
                "Hindia Official",
                "Pamungkas Official Audio",
                "Nadin Amizah Official"
            )
            return streamIndividualTracksFromQueries(
                queries = queries,
                perQueryLimit = 4,
                genreLabel = "Pilihan",
                maxTotal = 24,
                sortByMostListened = true
            )
        }

        val queries = when (genre.lowercase()) {
            "pop indonesia" -> listOf("Tulus Official", "Bernadya Official", "Mahalini Official", "Tiara Andini Official")
            "acoustic" -> listOf("Fourtwnty Official", "Payung Teduh Official", "Banda Neira Official", "Feby Putri Official")
            "rock" -> listOf("Sheila On 7 Official", "Noah Official", "Dewa 19 Official", "For Revenge Official")
            "dangdut" -> listOf("Denny Caknan Official", "Happy Asmara Official", "Ndarboy Genk Official")
            "r&b" -> listOf("Rizky Febian Official", "Afgan Official", "Raisa Official", "Isyana Sarasvati Official")
            "jazz" -> listOf("Tompi Official", "Maliq D Essentials Official", "Ardhito Pramono Official")
            "lo-fi" -> listOf("Pamungkas Official", "Reality Club Official", "Hindia Official", "Nadin Amizah Official")
            else -> listOf("$genre Official Audio")
        }

        return streamIndividualTracksFromQueries(
            queries = queries,
            perQueryLimit = 4,
            genreLabel = genre,
            maxTotal = 20,
            sortByMostListened = true,
            forceGenre = genre
        )
    }

    private fun streamIndividualTracksFromQueries(
        queries: List<String>,
        perQueryLimit: Int,
        genreLabel: String,
        maxTotal: Int,
        sortByMostListened: Boolean = true,
        forceGenre: String? = null
    ): Flow<Resource<List<Track>>> = channelFlow {
        send(Resource.Loading)
        val mutex = Mutex()
        val accumulated = linkedMapOf<String, Track>()

        coroutineScope {
            queries.forEach { query ->
                launch {
                    try {
                        val base = musicProvider.search(query)
                            .filter { isIndividualArtistTrack(it) }
                        val picked = if (sortByMostListened) {
                            base.sortedByDescending { it.playCount }.take(perQueryLimit)
                        } else {
                            base.take(perQueryLimit)
                        }

                        // Emit lagu 1 per 1 secara progresif agar daftar langsung muncul dan mengalir mulus
                        for (raw in picked) {
                            val resolvedGenre = forceGenre
                                ?: if (raw.genre == "Various") genreLabel else raw.genre
                            val track = raw.copy(
                                genre = resolvedGenre,
                                isFavorite = favoriteDao.isFavorite(raw.id)
                            )
                            val snapshot = mutex.withLock {
                                if (!accumulated.containsKey(track.id)) {
                                    accumulated[track.id] = track
                                    val values = if (sortByMostListened) {
                                        accumulated.values.sortedByDescending { it.playCount }
                                    } else {
                                        accumulated.values.toList()
                                    }
                                    values.take(maxTotal)
                                } else {
                                    null
                                }
                            }
                            if (snapshot != null) {
                                send(Resource.Success(snapshot))
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }

        val finalSnapshot = mutex.withLock {
            val values = if (sortByMostListened) {
                accumulated.values.sortedByDescending { it.playCount }
            } else {
                accumulated.values.toList()
            }
            values.take(maxTotal)
        }
        send(Resource.Success(finalSnapshot))
    }

    override fun getTracksByTag(tag: String, limit: Int): Flow<Resource<List<Track>>> {
        return getTracksByGenre(tag)
    }

    override fun getAllTracks(): Flow<Resource<List<Track>>> {
        return getTracksByGenre("Semua")
    }

    private suspend fun fetchIndividualTracksFromQueries(
        queries: List<String>,
        perQueryLimit: Int,
        genreLabel: String,
        sortByMostListened: Boolean = false
    ): List<Track> = coroutineScope {
        val perQueryLists = queries.map { q ->
            async {
                try {
                    val base = musicProvider.search(q)
                        .filter { isIndividualArtistTrack(it) }
                    val picked = if (sortByMostListened) {
                        base.sortedByDescending { it.playCount }.take(perQueryLimit)
                    } else {
                        base.take(perQueryLimit)
                    }
                    picked.map { it.copy(genre = if (it.genre == "Various") genreLabel else it.genre) }
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll()

        if (sortByMostListened) {
            return@coroutineScope perQueryLists
                .flatten()
                .distinctBy { it.id }
                .sortedByDescending { it.playCount }
        }

        // Interleave results across artists so Home feels varied rather than 4 songs by 1 artist in a row
        val interleaved = mutableListOf<Track>()
        val maxLen = perQueryLists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in perQueryLists) {
                if (i < list.size) {
                    interleaved.add(list[i])
                }
            }
        }
        interleaved.distinctBy { it.id }
    }

    override fun getTrackDetails(trackId: String): Flow<Resource<Track>> = flow {
        emit(Resource.Loading)
        try {
            var track: Track? = null
            if (trackId.startsWith("spotify_") || isSpotifyInput(trackId)) {
                track = fallbackProvider?.getTrackDetails(trackId)
            } else {
                track = musicProvider.getTrackDetails(trackId)
                if (track == null && fallbackProvider != null) {
                    track = fallbackProvider.getTrackDetails(trackId)
                }
            }

            if (track == null) {
                val searchList = musicProvider.search(trackId)
                track = searchList.firstOrNull { it.id == trackId } ?: searchList.firstOrNull()
                if (track == null && fallbackProvider != null) {
                    val fallbackList = fallbackProvider.search(trackId)
                    track = fallbackList.firstOrNull { it.id == trackId } ?: fallbackList.firstOrNull()
                }
            }

            if (track != null) {
                emit(Resource.Success(track.copy(isFavorite = favoriteDao.isFavorite(track.id))))
            } else {
                emit(Resource.Error("Lagu tidak ditemukan."))
            }
        } catch (e: Exception) {
            emit(Resource.Error("Gagal memuat detail lagu: ${e.localizedMessage ?: "Koneksi terputus"}"))
        }
    }

    private fun isSpotifyInput(input: String): Boolean {
        val trimmed = input.trim()
        return trimmed.contains("spotify.com") ||
               trimmed.contains("spotify.link") ||
               trimmed.startsWith("spotify:") ||
               (trimmed.length == 22 && trimmed.all { it.isLetterOrDigit() })
    }

    companion object {
        private val COMPILATION_KEYWORDS = listOf(
            "kumpulan",
            "kompilasi",
            "compilation",
            "nonstop",
            "non-stop",
            "full album",
            "top hits",
            "lagu terhits",
            "lagu terbaru",
            "lagu populer",
            "playlist",
            "megamix",
            "medley",
            "1 jam",
            "2 jam",
            "3 jam",
            "1 hour",
            "2 hours",
            "terbaik 20",
            "hits 20",
            "viral tiktok",
            "lagu galau",
            "lagu enak"
        )

        private val REUPLOADER_KEYWORDS = listOf(
            "starhits",
            "saira fvnky",
            "indo musik",
            "musik hits",
            "top chart"
        )

        fun isIndividualArtistTrack(track: Track): Boolean {
            // Reject compilation/mix durations (> 10 minutes) or ultra-short clips (< 45s when known)
            if (track.durationSeconds > 600) return false
            if (track.durationSeconds in 1..44) return false

            val lowerTitle = track.title.lowercase()
            val lowerArtist = track.artistName.lowercase()

            if (COMPILATION_KEYWORDS.any { lowerTitle.contains(it) }) return false
            if (REUPLOADER_KEYWORDS.any { lowerArtist.contains(it) }) return false

            return true
        }
    }
}
