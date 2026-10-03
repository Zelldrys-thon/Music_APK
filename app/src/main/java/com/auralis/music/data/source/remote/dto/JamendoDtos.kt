package com.auralis.music.data.source.remote.dto

import com.auralis.music.core.model.Track
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class JamendoResponseDto<T>(
    @SerialName("headers") val headers: JamendoHeadersDto? = null,
    @SerialName("results") val results: List<T> = emptyList()
)

@Serializable
data class JamendoHeadersDto(
    @SerialName("status") val status: String = "",
    @SerialName("code") val code: Int = 0,
    @SerialName("error_message") val errorMessage: String = "",
    @SerialName("results_count") val resultsCount: Int = 0
)

@Serializable
data class JamendoTrackDto(
    @SerialName("id") val id: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("duration") val duration: Int = 0,
    @SerialName("artist_id") val artistId: String = "",
    @SerialName("artist_name") val artistName: String = "",
    @SerialName("album_name") val albumName: String = "",
    @SerialName("album_id") val albumId: String = "",
    @SerialName("album_image") val albumImage: String = "",
    @SerialName("image") val image: String = "",
    @SerialName("audio") val audio: String = "",
    @SerialName("audiodownload") val audioDownload: String = "",
    @SerialName("releasedate") val releaseDate: String = "",
    @SerialName("shareurl") val shareUrl: String = "",
    @SerialName("musicinfo") val musicInfo: JamendoMusicInfoDto? = null
) {
    fun toDomain(): Track {
        val audioUrl = audio.ifBlank { audioDownload }
        val coverUrl = image.ifBlank { albumImage }
        val rawGenre = musicInfo?.tags?.genres?.split(" ", ",")?.firstOrNull { it.isNotBlank() }
            ?: musicInfo?.tags?.vartags?.split(" ", ",")?.firstOrNull { it.isNotBlank() }
            ?: "Various"
        val formattedGenre = rawGenre.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        return Track(
            id = id,
            title = name,
            artistName = artistName,
            albumTitle = albumName,
            durationSeconds = duration,
            audioUrl = audioUrl,
            coverImageUrl = coverUrl,
            releaseDate = releaseDate,
            genre = formattedGenre
        )
    }
}

@Serializable
data class JamendoMusicInfoDto(
    @SerialName("tags") val tags: JamendoTagsDto? = null
)

@Serializable
data class JamendoTagsDto(
    @SerialName("genres") val genres: String = "",
    @SerialName("instruments") val instruments: String = "",
    @SerialName("vartags") val vartags: String = ""
)
