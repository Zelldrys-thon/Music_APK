package com.auralis.music.player

import com.auralis.music.core.model.Track
import com.auralis.music.data.provider.MusicProvider
import java.util.concurrent.ConcurrentHashMap

sealed class PlaybackStreamResult {
    data class Available(
        val streamUrl: String,
        val format: String = "audio/mp4",
        val expiresAtMs: Long = 0L
    ) : PlaybackStreamResult()

    data class Restricted(
        val reason: String = "Konten dilindungi oleh hak cipta layanan. Hubungkan PlaybackProvider berlisensi untuk memutar audio stream secara sah."
    ) : PlaybackStreamResult()

    data class Error(
        val message: String
    ) : PlaybackStreamResult()
}

/**
 * Interface provider untuk pemutaran audio.
 * Memisahkan sumber metadata dengan evaluasi stream audio.
 */
interface PlaybackProvider {
    suspend fun resolveStream(track: Track): PlaybackStreamResult
    suspend fun prefetchStream(track: Track) {}
}

/**
 * Implementasi DefaultPlaybackProvider yang terintegrasi dengan MusicProvider (NewPipe).
 * Jika stream audio terbuka tersedia dari provider, kembalikan Available.
 * Jika stream tidak dapat diekstrak (DRM, page reload required, bot protection),
 * kembalikan status error normal tanpa membuat data palsu atau bypass ilegal.
 */
class DefaultPlaybackProvider(
    private val musicProvider: MusicProvider? = null,
    private val offlineTrackManager: com.auralis.music.data.offline.OfflineTrackManager? = null
) : PlaybackProvider {

    private data class CachedStream(
        val result: PlaybackStreamResult.Available,
        val cachedAtMs: Long
    )

    private val streamCache = ConcurrentHashMap<String, CachedStream>()

    override suspend fun prefetchStream(track: Track) {
        if (track.id.isBlank()) return
        val existing = streamCache[track.id]
        if (existing != null && (System.currentTimeMillis() - existing.cachedAtMs) < CACHE_TTL_MS) {
            return
        }
        resolveStream(track)
    }

    override suspend fun resolveStream(track: Track): PlaybackStreamResult {
        // 0. Prioritaskan file offline lokal jika tersedia (dapat diputar tanpa internet)
        val offlineUri = offlineTrackManager?.getOfflineFileUri(track.id)
        if (!offlineUri.isNullOrBlank()) {
            return PlaybackStreamResult.Available(
                streamUrl = offlineUri,
                format = "audio/mp4"
            )
        }

        // 0.5 Cek cache stream di memori agar lagu langsung mulai tanpa jeda
        val cached = streamCache[track.id]
        if (cached != null && (System.currentTimeMillis() - cached.cachedAtMs) < CACHE_TTL_MS) {
            return cached.result
        }

        // 1. Cek apakah track sudah memiliki stream URL aktif
        val existingUrl = track.playbackInfo?.streamUrl?.trim()
            ?: track.audioUrl.trim()

        if (existingUrl.isNotBlank() && (existingUrl.startsWith("http://") || existingUrl.startsWith("https://"))) {
            val available = PlaybackStreamResult.Available(
                streamUrl = existingUrl,
                format = track.playbackInfo?.mimeType ?: "audio/mp4"
            )
            streamCache[track.id] = CachedStream(available, System.currentTimeMillis())
            return available
        }

        // 2. Evaluasi melalui MusicProvider (NewPipeExtractor)
        if (musicProvider != null && track.id.isNotBlank()) {
            val detailedTrack = musicProvider.getTrackDetails(track.id)
            val info = detailedTrack?.playbackInfo
            if (info != null && info.isStreamAvailable && info.streamUrl.isNotBlank()) {
                val available = PlaybackStreamResult.Available(
                    streamUrl = info.streamUrl,
                    format = info.mimeType
                )
                streamCache[track.id] = CachedStream(available, System.currentTimeMillis())
                return available
            } else if (info != null && !info.isStreamAvailable) {
                return PlaybackStreamResult.Error(
                    info.statusMessage.ifBlank { "Stream audio tidak tersedia dari provider ${musicProvider.providerName}" }
                )
            }
        }

        return when {
            track.id.isNotBlank() -> {
                PlaybackStreamResult.Restricted(
                    reason = "\"${track.title}\" dilindungi oleh hak cipta YouTube Music. Sediakan PlaybackProvider berlisensi untuk memutar stream secara sah."
                )
            }
            else -> {
                PlaybackStreamResult.Error("Sumber audio tidak valid.")
            }
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 2 * 60 * 60 * 1000L
    }
}
