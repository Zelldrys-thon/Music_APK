package com.auralis.music.data.provider

import android.util.Log
import com.auralis.music.core.model.Album
import com.auralis.music.core.model.Artist
import com.auralis.music.core.model.PlaybackInfo
import com.auralis.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Adapter & Provider untuk resolver musik Spotify berbasis @coflyn/scrapr.
 * Berperan sebagai provider cadangan (fallback) untuk Auralis ketika API utama
 * tidak menemukan lagu, atau ketika pengguna memasukkan Spotify URL / Spotify ID.
 *
 * Sesuai prinsip legalitas:
 * - Tidak membypass DRM, proteksi, atau enkripsi Spotify.
 * - Tidak meng-cache atau mendownload full-track Spotify secara ilegal.
 * - Mengutamakan metadata resmi: judul, artis, album, thumbnail, durasi, identifier.
 * - Memanfaatkan preview audio resmi (30 detik) yang disediakan oleh sumber secara sah.
 */
class SpotifyScraprProvider(
    private val okHttpClient: OkHttpClient,
    private val bridgeHostUrl: String = DEFAULT_BRIDGE_URL
) : MusicProvider {

    override val providerName: String = "Spotify (Scrapr)"

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val shortClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    @Serializable
    private data class BridgeResolveResponse(
        val success: Boolean = false,
        val count: Int = 0,
        val resolver: String = "",
        val data: List<Track> = emptyList(),
        val message: String? = null
    )

    override suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        // 1. Coba selesaikan via Scrapr Bridge Service internal jika berjalan
        val bridgeResults = resolveViaBridge(trimmed)
        if (bridgeResults.isNotEmpty()) {
            return@withContext bridgeResults
        }

        // 2. Fallback native: Jika bridge offline atau query langsung URL/ID Spotify
        val directResult = resolveDirectly(trimmed)
        if (directResult != null) {
            return@withContext listOf(directResult)
        }

        emptyList()
    }

    override suspend fun getTrackDetails(trackIdOrUrl: String): Track? = withContext(Dispatchers.IO) {
        val trimmed = trackIdOrUrl.trim()
        if (trimmed.isEmpty()) return@withContext null

        val cleanIdOrUrl = if (trimmed.startsWith("spotify_")) {
            trimmed.removePrefix("spotify_")
        } else {
            trimmed
        }

        // 1. Coba melalui Bridge Service
        val bridgeResults = resolveViaBridge(cleanIdOrUrl)
        val matched = bridgeResults.firstOrNull { it.id == trimmed || it.id.endsWith(cleanIdOrUrl) }
            ?: bridgeResults.firstOrNull()

        if (matched != null) return@withContext matched

        // 2. Fallback native
        resolveDirectly(cleanIdOrUrl)
    }

    override suspend fun getArtist(artistIdOrUrl: String): Artist? = withContext(Dispatchers.IO) {
        // Spotify Artist metadata resolver
        val tracks = search(artistIdOrUrl)
        if (tracks.isNotEmpty()) {
            val first = tracks.first()
            Artist(
                id = "spotify_artist_${first.artistName.hashCode()}",
                name = first.artistName,
                imageUrl = first.coverImageUrl,
                trackCount = tracks.size
            )
        } else null
    }

    override suspend fun getAlbum(albumIdOrUrl: String): Album? = withContext(Dispatchers.IO) {
        val tracks = search(albumIdOrUrl)
        if (tracks.isNotEmpty()) {
            val first = tracks.first()
            Album(
                id = "spotify_album_${first.albumTitle.hashCode()}",
                name = first.albumTitle.ifBlank { first.title },
                artistName = first.artistName,
                coverImageUrl = first.coverImageUrl,
                releaseDate = first.releaseDate
            )
        } else null
    }

    override suspend fun getPlaylist(playlistIdOrUrl: String): List<Track> = withContext(Dispatchers.IO) {
        search(playlistIdOrUrl)
    }

    /**
     * Memanggil service internal bridge Scrapr Node.js (POST /api/spotify/resolve).
     */
    private fun resolveViaBridge(input: String): List<Track> {
        val endpoints = listOf(
            "$bridgeHostUrl/api/spotify/resolve",
            "http://127.0.0.1:3000/api/spotify/resolve"
        )

        for (url in endpoints) {
            try {
                val jsonBody = """{"input": ${escapeJson(input)}}"""
                val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())

                val request = Request.Builder()
                    .url(url)
                    .post(body)
                    .addHeader("Accept", "application/json")
                    .build()

                val response = shortClient.newCall(request).execute()
                if (response.isSuccessful) {
                    val responseStr = response.body?.string() ?: ""
                    val parsed = jsonParser.decodeFromString<BridgeResolveResponse>(responseStr)
                    if (parsed.success && parsed.data.isNotEmpty()) {
                        Log.d(TAG, "Bridge resolved successfully with ${parsed.data.size} track(s)")
                        return parsed.data
                    }
                }
            } catch (e: Exception) {
                // Bridge mungkin tidak aktif pada alamat ini, lanjutkan fallback
                Log.d(TAG, "Bridge check at $url failed: ${e.message}")
            }
        }
        return emptyList()
    }

    /**
     * Resolusi langsung native (in-process fallback):
     * Mengakses halaman publik Spotify embed secara legal untuk mendapatkan metadata
     * dan audio preview resmi jika tersedia.
     */
    private fun resolveDirectly(input: String): Track? {
        val trackId = extractTrackId(input) ?: return null
        val embedUrl = "https://open.spotify.com/embed/track/$trackId"

        try {
            val request = Request.Builder()
                .url(embedUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                )
                .build()

            val response = shortClient.newCall(request).execute()
            if (!response.isSuccessful) return null

            val html = response.body?.string() ?: return null

            // Ekstrak blok JSON entity di dalam embed script
            val entityPattern = Pattern.compile(""""entity":\s*(\{[^<]+?\})\s*,\s*"related"""")
            var matcher = entityPattern.matcher(html)

            var entityJson = ""
            if (matcher.find()) {
                entityJson = matcher.group(1) ?: ""
            } else {
                // Pola alternatif script NEXT_DATA atau state data
                val altPattern = Pattern.compile(""""entity":\s*(\{"type":"track"[^<]+?\})\s*\}""")
                matcher = altPattern.matcher(html)
                if (matcher.find()) {
                    entityJson = matcher.group(1) ?: ""
                }
            }

            // Fallback manual regex jika JSON nested
            val title = extractJsonString(html, """"name":\s*"([^"]+)"""")
                ?: extractJsonString(html, """"title":\s*"([^"]+)"""")
                ?: "Spotify Track"

            val artist = extractJsonString(html, """"artists":\s*\[\{"name":\s*"([^"]+)"""")
                ?: extractJsonString(html, """"artist":\s*"([^"]+)"""")
                ?: "Artis Spotify"

            val previewUrl = extractJsonString(html, """"audioPreview":\s*\{"url":\s*"([^"]+)"""")
                ?: ""

            val coverUrl = extractJsonString(html, """"image":\s*\[\{"url":\s*"([^"]+)"""")
                ?: extractJsonString(html, """"coverUrl":\s*"([^"]+)"""")
                ?: ""

            val durationMs = extractJsonNumber(html, """"duration":\s*(\d+)""") ?: 0L
            val durationSeconds = (durationMs / 1000).toInt()

            val hasPreview = previewUrl.isNotBlank() && previewUrl.startsWith("http")

            val playback = PlaybackInfo(
                streamUrl = if (hasPreview) previewUrl else "",
                mimeType = "audio/mpeg",
                bitrate = 160000,
                isStreamAvailable = hasPreview,
                statusMessage = if (hasPreview) {
                    "Preview resmi Spotify (30 detik)"
                } else {
                    "Preview audio tidak tersedia. Full-track Spotify dilindungi hak cipta."
                }
            )

            return Track(
                id = "spotify_$trackId",
                title = title,
                artistName = artist,
                albumTitle = "",
                durationSeconds = durationSeconds,
                audioUrl = if (hasPreview) previewUrl else "",
                coverImageUrl = coverUrl,
                releaseDate = "",
                genre = "Spotify",
                playCount = 0,
                isFavorite = false,
                source = providerName,
                playbackInfo = playback
            )
        } catch (e: Exception) {
            Log.d(TAG, "Direct embed resolve failed for $trackId: ${e.message}")
            return null
        }
    }

    private fun extractTrackId(input: String): String? {
        val trimmed = input.trim()
        val urlPattern = Pattern.compile("""spotify\.com/track/([a-zA-Z0-9]{22})""")
        val urlMatcher = urlPattern.matcher(trimmed)
        if (urlMatcher.find()) return urlMatcher.group(1)

        val uriPattern = Pattern.compile("""spotify:track:([a-zA-Z0-9]{22})""")
        val uriMatcher = uriPattern.matcher(trimmed)
        if (uriMatcher.find()) return uriMatcher.group(1)

        if (trimmed.length == 22 && trimmed.all { it.isLetterOrDigit() }) {
            return trimmed
        }
        return null
    }

    private fun extractJsonString(source: String, regex: String): String? {
        val p = Pattern.compile(regex)
        val m = p.matcher(source)
        return if (m.find()) m.group(1) else null
    }

    private fun extractJsonNumber(source: String, regex: String): Long? {
        val p = Pattern.compile(regex)
        val m = p.matcher(source)
        return if (m.find()) m.group(1)?.toLongOrNull() else null
    }

    private fun escapeJson(str: String): String {
        return buildString {
            append('"')
            for (c in str) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }
    }

    companion object {
        private const val TAG = "SpotifyScrapr"
        // 10.0.2.2 mengarah ke localhost host machine pada Android Emulator
        const val DEFAULT_BRIDGE_URL = "http://10.0.2.2:3000"
    }
}
