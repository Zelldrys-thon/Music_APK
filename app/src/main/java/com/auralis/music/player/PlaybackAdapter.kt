package com.auralis.music.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.auralis.music.core.model.Track

/**
 * Adapter untuk mengubah informasi track dan playback dari provider
 * menjadi MediaItem yang kompatibel dengan Media3 / ExoPlayer.
 */
object PlaybackAdapter {

    /**
     * Mengubah Track menjadi MediaItem jika URL stream audio tersedia.
     * Mengembalikan null jika stream audio tidak tersedia atau tidak kompatibel.
     */
    fun toMediaItem(track: Track): MediaItem? {
        val streamUrl = when {
            track.playbackInfo?.isStreamAvailable == true && track.playbackInfo.streamUrl.isNotBlank() -> {
                track.playbackInfo.streamUrl
            }
            track.audioUrl.isNotBlank() && (
                track.audioUrl.startsWith("http://") ||
                track.audioUrl.startsWith("https://") ||
                track.audioUrl.startsWith("file://")
            ) -> {
                track.audioUrl
            }
            else -> null
        } ?: return null

        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(if (track.thumbnailUrl.isNotBlank()) Uri.parse(track.thumbnailUrl) else null)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(mediaMetadata)
            .build()
    }
}
