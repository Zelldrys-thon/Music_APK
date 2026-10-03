package com.auralis.music.data.source.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.auralis.music.core.model.Playlist
import com.auralis.music.core.model.Track

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val coverImageUrl: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(trackCount: Int = 0): Playlist = Playlist(
        id = id,
        title = title,
        description = description,
        coverImageUrl = coverImageUrl,
        trackCount = trackCount,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId"]), Index(value = ["trackId"])]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String = "",
    val durationSeconds: Int = 0,
    val audioUrl: String,
    val coverImageUrl: String = "",
    val genre: String = "Various",
    val orderIndex: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
) {
    fun toDomainTrack(): Track = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationSeconds = durationSeconds,
        audioUrl = audioUrl,
        coverImageUrl = coverImageUrl,
        genre = genre
    )
}

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey
    val trackId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String = "",
    val durationSeconds: Int = 0,
    val audioUrl: String,
    val coverImageUrl: String = "",
    val genre: String = "Various",
    val addedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): Track = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationSeconds = durationSeconds,
        audioUrl = audioUrl,
        coverImageUrl = coverImageUrl,
        genre = genre,
        isFavorite = true
    )

    companion object {
        fun fromDomain(track: Track): FavoriteTrackEntity = FavoriteTrackEntity(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            albumTitle = track.albumTitle,
            durationSeconds = track.durationSeconds,
            audioUrl = track.audioUrl,
            coverImageUrl = track.coverImageUrl,
            genre = track.genre,
            addedAt = System.currentTimeMillis()
        )
    }
}

@Entity(
    tableName = "playback_history",
    indices = [Index(value = ["playedAt"])]
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val trackId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String = "",
    val durationSeconds: Int = 0,
    val audioUrl: String,
    val coverImageUrl: String = "",
    val genre: String = "Various",
    val playedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): Track = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationSeconds = durationSeconds,
        audioUrl = audioUrl,
        coverImageUrl = coverImageUrl,
        genre = genre
    )

    companion object {
        fun fromDomain(track: Track): PlaybackHistoryEntity = PlaybackHistoryEntity(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            albumTitle = track.albumTitle,
            durationSeconds = track.durationSeconds,
            audioUrl = track.audioUrl,
            coverImageUrl = track.coverImageUrl,
            genre = track.genre,
            playedAt = System.currentTimeMillis()
        )
    }
}
