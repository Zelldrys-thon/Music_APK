package com.auralis.music.data.repository

import com.auralis.music.core.model.Playlist
import com.auralis.music.core.model.Track
import com.auralis.music.data.source.local.dao.FavoriteDao
import com.auralis.music.data.source.local.dao.PlaylistDao
import com.auralis.music.data.source.local.entity.FavoriteTrackEntity
import com.auralis.music.data.source.local.entity.PlaylistEntity
import com.auralis.music.data.source.local.entity.PlaylistTrackCrossRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PlaylistRepositoryImpl(
    private val playlistDao: PlaylistDao,
    private val favoriteDao: FavoriteDao
) : PlaylistRepository {

    override fun getAllPlaylists(): Flow<List<Playlist>> {
        return playlistDao.getAllPlaylists().map { entities ->
            entities.map { entity ->
                val count = playlistDao.getTrackCountForPlaylist(entity.id)
                entity.toDomain(trackCount = count)
            }
        }
    }

    override suspend fun getPlaylistById(playlistId: Long): Playlist? {
        val entity = playlistDao.getPlaylistById(playlistId) ?: return null
        val count = playlistDao.getTrackCountForPlaylist(playlistId)
        return entity.toDomain(trackCount = count)
    }

    override suspend fun createPlaylist(
        title: String,
        description: String,
        coverImageUrl: String
    ): Long {
        val entity = PlaylistEntity(
            title = title,
            description = description,
            coverImageUrl = coverImageUrl,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        return playlistDao.insertPlaylist(entity)
    }

    override suspend fun updatePlaylist(playlistId: Long, title: String, description: String, coverImageUrl: String?) {
        playlistDao.getPlaylistById(playlistId)?.let { current ->
            playlistDao.updatePlaylist(
                current.copy(
                    title = title,
                    description = description,
                    coverImageUrl = coverImageUrl ?: current.coverImageUrl,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    override fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>> {
        return playlistDao.getTracksForPlaylist(playlistId).map { refs ->
            refs.map { it.toDomainTrack() }
        }
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
        val currentCount = playlistDao.getTrackCountForPlaylist(playlistId)
        val crossRef = PlaylistTrackCrossRef(
            playlistId = playlistId,
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            albumTitle = track.albumTitle,
            durationSeconds = track.durationSeconds,
            audioUrl = track.audioUrl,
            coverImageUrl = track.coverImageUrl,
            genre = track.genre,
            orderIndex = currentCount
        )
        playlistDao.addTrackToPlaylist(crossRef)

        // Update playlist updatedAt timestamp
        playlistDao.getPlaylistById(playlistId)?.let { current ->
            playlistDao.updatePlaylist(current.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    override suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    override suspend fun reorderPlaylistTracks(playlistId: Long, orderedTracks: List<Track>) {
        orderedTracks.forEachIndexed { index, track ->
            playlistDao.updateTrackOrder(playlistId, track.id, index)
        }
    }

    override fun getFavoriteTracks(): Flow<List<Track>> {
        return favoriteDao.getAllFavorites().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun isFavorite(trackId: String): Flow<Boolean> {
        return favoriteDao.isFavoriteFlow(trackId)
    }

    override suspend fun toggleFavorite(track: Track): Boolean {
        val currentlyFav = favoriteDao.isFavorite(track.id)
        if (currentlyFav) {
            favoriteDao.deleteFavorite(track.id)
            return false
        } else {
            favoriteDao.insertFavorite(FavoriteTrackEntity.fromDomain(track))
            return true
        }
    }
}
