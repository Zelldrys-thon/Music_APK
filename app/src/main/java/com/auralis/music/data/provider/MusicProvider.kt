package com.auralis.music.data.provider

import com.auralis.music.core.model.Album
import com.auralis.music.core.model.Artist
import com.auralis.music.core.model.Track

/**
 * Kontrak provider musik modular Auralis.
 * Memisahkan sumber data backend dari Repository dan UI.
 */
interface MusicProvider {
    val providerName: String

    /**
     * Pencarian lagu berdasarkan kata kunci.
     */
    suspend fun search(query: String): List<Track>

    /**
     * Mendapatkan informasi artis/channel.
     */
    suspend fun getArtist(artistIdOrUrl: String): Artist?

    /**
     * Mendapatkan informasi album.
     */
    suspend fun getAlbum(albumIdOrUrl: String): Album?

    /**
     * Mendapatkan daftar lagu dalam playlist.
     */
    suspend fun getPlaylist(playlistIdOrUrl: String): List<Track>

    /**
     * Mendapatkan detail lengkap lagu beserta informasi playback stream.
     */
    suspend fun getTrackDetails(trackIdOrUrl: String): Track?
}
