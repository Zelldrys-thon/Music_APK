package com.auralis.music.data.source.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class iTunesSearchResponseDto(
    @SerialName("resultCount") val resultCount: Int = 0,
    @SerialName("results") val results: List<iTunesTrackDto> = emptyList()
)

@Serializable
data class iTunesTrackDto(
    @SerialName("trackName") val trackName: String? = null,
    @SerialName("artistName") val artistName: String? = null,
    @SerialName("collectionName") val collectionName: String? = null,
    @SerialName("artworkUrl100") val artworkUrl100: String? = null,
    @SerialName("primaryGenreName") val primaryGenreName: String? = null,
    @SerialName("releaseDate") val releaseDate: String? = null
) {
    val highResArtwork: String?
        get() = artworkUrl100?.replace("100x100bb", "600x600bb")
}
