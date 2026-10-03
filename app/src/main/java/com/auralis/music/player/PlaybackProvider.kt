package com.auralis.music.player

import com.auralis.music.core.model.Track

sealed class PlaybackStreamResult {
    data class Available(
        val streamUrl: String,
        val format: String = "audio/mp4",
        val expiresAtMs: Long = 0L
    ) : PlaybackStreamResult()

    data class Restricted(
        val reason: String = "Konten YouTube Music dilindungi oleh hak cipta. Hubungkan PlaybackProvider berlisensi untuk memutar audio stream secara sah."
    ) : PlaybackStreamResult()

    data class Error(
        val message: String
    ) : PlaybackStreamResult()
}

/**
 * Interface provider untuk pemutaran audio.
 * Memisahkan sumber metadata (YouTube Music) dengan sumber stream audio yang sah/berlisensi.
 */
interface PlaybackProvider {
    suspend fun resolveStream(track: Track): PlaybackStreamResult
}

/**
 * Default implementation of PlaybackProvider.
 * Evaluates whether a track has an accessible stream URL or is protected by copyright.
 */
class DefaultPlaybackProvider : PlaybackProvider {
    override suspend fun resolveStream(track: Track): PlaybackStreamResult {
        val url = track.audioUrl.trim()
        return when {
            url.isNotBlank() && (url.startsWith("http://") || url.startsWith("https://")) -> {
                PlaybackStreamResult.Available(streamUrl = url)
            }
            track.id.isNotBlank() -> {
                // Track originates from YouTube Music catalog without direct open stream
                PlaybackStreamResult.Restricted(
                    reason = "\"${track.title}\" dilindungi oleh hak cipta YouTube Music. Sediakan PlaybackProvider berlisensi untuk memutar stream secara sah."
                )
            }
            else -> {
                PlaybackStreamResult.Error("Sumber audio tidak tersedia.")
            }
        }
    }
}
