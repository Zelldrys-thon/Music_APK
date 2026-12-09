package com.auralis.music.data.repository

import com.auralis.music.core.model.Playlist
import com.auralis.music.core.model.Track
import kotlinx.coroutines.flow.Flow

interface PlaylistRepository {
    fun getAllPlaylists(): Flow<List<Playlist>>
    suspend fun getPlaylistById(playlistId: Long): Playlist?
    suspend fun createPlaylist(title: String, description: String = "", coverImageUrl: String = ""): Long
    suspend fun updatePlaylist(playlistId: Long, title: String, description: String, coverImageUrl: String? = null)
    suspend fun deletePlaylist(playlistId: Long)
    fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>>
    suspend fun addTrackToPlaylist(playlistId: Long, track: Track)
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)
    suspend fun reorderPlaylistTracks(playlistId: Long, orderedTracks: List<Track>)
    fun getFavoriteTracks(): Flow<List<Track>>
    fun isFavorite(trackId: String): Flow<Boolean>
    suspend fun toggleFavorite(track: Track): Boolean
}
