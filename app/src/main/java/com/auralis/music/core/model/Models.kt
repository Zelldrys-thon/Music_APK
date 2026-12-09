package com.auralis.music.core.model

import kotlinx.serialization.Serializable

@Serializable
data class PlaybackInfo(
    val streamUrl: String = "",
    val mimeType: String = "audio/mp4",
    val bitrate: Int = 0,
    val isStreamAvailable: Boolean = false,
    val statusMessage: String = ""
)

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
    val audioUrl: String = "",
    val coverImageUrl: String = "",
    val releaseDate: String = "",
    val genre: String = "Various",
    val playCount: Long = 0,
    val isFavorite: Boolean = false,
    val source: String = "NewPipe",
    val playbackInfo: PlaybackInfo? = null
) {
    val artist: String get() = artistName
    val album: String get() = albumTitle
    val thumbnailUrl: String get() = coverImageUrl
    val duration: Int get() = durationSeconds
    val displayTitle: String get() = cleanTitle(title, artistName)

    val formattedDuration: String
        get() {
            val minutes = durationSeconds / 60
            val seconds = durationSeconds % 60
            return "%d:%02d".format(minutes, seconds)
        }

    companion object {
        private val NON_TITLE_SUFFIXES = setOf(
            "official", "official video", "official music video", "official audio",
            "official lyric video", "lyric video", "lyrics", "audio", "mv", "live", "remix"
        )

        fun cleanTitle(rawTitle: String, artistName: String = ""): String {
            var text = rawTitle.trim()
            if (text.isEmpty()) return text

            val sepMatch = Regex("""\s+[-–—|]\s+""").find(text)
            if (sepMatch != null) {
                val left = text.substring(0, sepMatch.range.first).trim()
                val right = text.substring(sepMatch.range.last + 1).trim()
                val rightLower = right.lowercase()
                if (right.isNotEmpty() && left.isNotEmpty() && NON_TITLE_SUFFIXES.none { rightLower == it }) {
                    text = right
                }
            } else {
                val dashIdx = text.indexOf('-')
                if (dashIdx in 2..32) {
                    val left = text.substring(0, dashIdx).trim()
                    val right = text.substring(dashIdx + 1).trim()
                    val artistClean = artistName.trim().lowercase()
                    val leftLower = left.lowercase()
                    val matchesArtist = artistClean.isNotEmpty() &&
                        (artistClean.contains(leftLower) || leftLower.contains(artistClean))
                    if (right.isNotEmpty() && (matchesArtist || right.contains(' '))) {
                        text = right
                    }
                }
            }

            val cleanArtist = artistName.trim()
            if (cleanArtist.length >= 2) {
                val prefixRegex = Regex("^" + Regex.escape(cleanArtist) + """\s*[:\-–—|]\s*""", RegexOption.IGNORE_CASE)
                text = text.replace(prefixRegex, "").trim()
            }

            return text.ifEmpty { rawTitle.trim() }
        }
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
