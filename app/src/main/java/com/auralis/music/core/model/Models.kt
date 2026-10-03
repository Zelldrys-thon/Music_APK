package com.auralis.music.core.model

import kotlinx.serialization.Serializable

/**
 * Domain representation of a music track in Auralis.
 * Decoupled from API DTOs and Database Entities.
 */
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String = "",
    val durationSeconds: Int = 0,
    val audioUrl: String,
    val coverImageUrl: String = "",
    val releaseDate: String = "",
    val genre: String = "Various",
    val playCount: Long = 0,
    val isFavorite: Boolean = false
) {
    val formattedDuration: String
        get() {
            val minutes = durationSeconds / 60
            val seconds = durationSeconds % 60
            return "%d:%02d".format(minutes, seconds)
        }
}

/**
 * Domain representation of an Artist.
 */
@Serializable
data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String = "",
    val trackCount: Int = 0
)

/**
 * Domain representation of an Album.
 */
@Serializable
data class Album(
    val id: String,
    val name: String,
    val artistName: String,
    val coverImageUrl: String = "",
    val releaseDate: String = ""
)

/**
 * Domain representation of a User Playlist.
 */
@Serializable
data class Playlist(
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val coverImageUrl: String = "",
    val trackCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Playback repeat modes.
 */
enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

/**
 * Discovery section category.
 */
enum class MusicSection {
    TRENDING,
    DISCOVERY,
    RECOMMENDED,
    GENRE_POP,
    GENRE_ROCK,
    GENRE_CHILL
}
