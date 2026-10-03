package com.auralis.music.data.source.remote.ytm

import com.auralis.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Native Kotlin / Android YouTube Music Innertube API Client.
 * Queries YouTube Music's WEB_REMIX API for live search, browse, and track metadata.
 */
class YouTubeMusicClient(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val BASE_URL = "https://music.youtube.com/youtubei/v1/"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        // Filter parameter for songs only in YouTube Music search
        private const val PARAMS_FILTER_SONGS = "EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
    }

    /**
     * Search songs, artists, and tracks on YouTube Music catalog.
     * Supports Indonesian (Judika, Bernadya, etc.) and International music.
     */
    suspend fun searchTracks(query: String, filterSongs: Boolean = true): List<Track> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()

        try {
            val payload = JSONObject().apply {
                put("context", createClientContext())
                put("query", cleanQuery)
                if (filterSongs) {
                    put("params", PARAMS_FILTER_SONGS)
                }
            }

            val request = Request.Builder()
                .url("${BASE_URL}search")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .build()

            val response = okHttpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                // If filtered search returns 400 or error, fallback to general search without params
                if (filterSongs) {
                    return@withContext searchTracks(cleanQuery, filterSongs = false)
                }
                return@withContext emptyList()
            }

            val responseBody = response.body?.string() ?: return@withContext emptyList()
            val jsonResponse = JSONObject(responseBody)
            val parsed = parseTracksFromInnerTube(jsonResponse)
            if (parsed.isEmpty() && filterSongs) {
                // Fallback to unfiltered search to ensure songs like video versions are found
                return@withContext searchTracks(cleanQuery, filterSongs = false)
            }
            parsed
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Browse popular and trending tracks from YouTube Music home catalog.
     */
    suspend fun getHomeBrowse(): List<Track> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("context", createClientContext())
                put("browseId", "FEmusic_home")
            }

            val request = Request.Builder()
                .url("${BASE_URL}browse")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .build()

            val response = okHttpClient.newCall(request).execute()
            if (!response.isSuccessful) return@withContext emptyList()

            val responseBody = response.body?.string() ?: return@withContext emptyList()
            val jsonResponse = JSONObject(responseBody)
            parseTracksFromInnerTube(jsonResponse)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun createClientContext(): JSONObject {
        return JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", "1.20240101.01.00")
                put("hl", "id")
                put("gl", "ID")
            })
        }
    }

    /**
     * Recursively walks the InnerTube JSON tree to find and parse all track renderers:
     * - musicResponsiveListItemRenderer
     * - musicTwoRowItemRenderer
     */
    private fun parseTracksFromInnerTube(root: JSONObject): List<Track> {
        val tracks = mutableListOf<Track>()
        val seenIds = mutableSetOf<String>()

        fun walk(element: Any) {
            when (element) {
                is JSONObject -> {
                    if (element.has("musicResponsiveListItemRenderer")) {
                        parseResponsiveItem(element.getJSONObject("musicResponsiveListItemRenderer"))?.let { track ->
                            if (seenIds.add(track.id)) tracks.add(track)
                        }
                    } else if (element.has("musicTwoRowItemRenderer")) {
                        parseTwoRowItem(element.getJSONObject("musicTwoRowItemRenderer"))?.let { track ->
                            if (seenIds.add(track.id)) tracks.add(track)
                        }
                    } else {
                        val keys = element.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            walk(element.get(key))
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until element.length()) {
                        walk(element.get(i))
                    }
                }
            }
        }

        walk(root)
        return tracks
    }

    private fun parseResponsiveItem(renderer: JSONObject): Track? {
        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        if (flexColumns.length() == 0) return null

        // 1. Title & VideoId
        var title = ""
        var videoId = ""

        val col0 = flexColumns.optJSONObject(0)
        val col0Renderer = col0?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
        val col0Text = col0Renderer?.optJSONObject("text")
        val col0Runs = col0Text?.optJSONArray("runs")

        if (col0Runs != null && col0Runs.length() > 0) {
            val firstRun = col0Runs.getJSONObject(0)
            title = firstRun.optString("text", "")
            val navEndpoint = firstRun.optJSONObject("navigationEndpoint")
            val watchEndpoint = navEndpoint?.optJSONObject("watchEndpoint")
            videoId = watchEndpoint?.optString("videoId", "") ?: ""
        }

        if (videoId.isBlank()) {
            val overlay = renderer.optJSONObject("overlay")
            val overlayRenderer = overlay?.optJSONObject("musicItemRendererOverlayRenderer")
            val content = overlayRenderer?.optJSONObject("content")
            val playButton = content?.optJSONObject("musicPlayButtonRenderer")
            val playNav = playButton?.optJSONObject("playNavigationEndpoint")
            val watch = playNav?.optJSONObject("watchEndpoint")
            videoId = watch?.optString("videoId", "") ?: ""
        }

        if (title.isBlank() || videoId.isBlank()) return null

        // 2. Artist, Album, Duration
        var artist = "YouTube Music"
        var album = "Single"
        var durationSec = 180

        if (flexColumns.length() > 1) {
            val col1 = flexColumns.optJSONObject(1)
            val col1Renderer = col1?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            val col1Text = col1Renderer?.optJSONObject("text")
            val col1Runs = col1Text?.optJSONArray("runs")

            if (col1Runs != null) {
                val parts = mutableListOf<String>()
                for (i in 0 until col1Runs.length()) {
                    val runText = col1Runs.getJSONObject(i).optString("text", "").trim()
                    if (runText.isNotEmpty() && runText != "•") {
                        parts.add(runText)
                    }
                }

                if (parts.isNotEmpty()) {
                    artist = parts[0]
                }
                if (parts.size >= 2) {
                    val lastPart = parts.last()
                    if (isDurationString(lastPart)) {
                        durationSec = parseDurationSeconds(lastPart)
                        if (parts.size >= 3) {
                            album = parts[1]
                        }
                    } else {
                        album = parts[1]
                    }
                }
                if (parts.size >= 3) {
                    val lastPart = parts.last()
                    if (isDurationString(lastPart)) {
                        durationSec = parseDurationSeconds(lastPart)
                    }
                }
            }
        }

        // 3. High quality thumbnail
        val thumbnailObj = renderer.optJSONObject("thumbnail")
        val thumbRenderer = thumbnailObj?.optJSONObject("musicThumbnailRenderer")
        val thumbInner = thumbRenderer?.optJSONObject("thumbnail")
        val thumbnails = thumbInner?.optJSONArray("thumbnails")

        var coverUrl = ""
        if (thumbnails != null && thumbnails.length() > 0) {
            val lastThumb = thumbnails.getJSONObject(thumbnails.length() - 1)
            coverUrl = lastThumb.optString("url", "")
            if (coverUrl.startsWith("//")) {
                coverUrl = "https:$coverUrl"
            }
            // Upgrade thumbnail resolution if standard thumbnail resizing pattern
            coverUrl = coverUrl.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
        }

        if (coverUrl.isBlank()) {
            coverUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        return Track(
            id = videoId,
            title = title,
            artistName = artist,
            albumTitle = album,
            durationSeconds = durationSec,
            audioUrl = "", // Decoupled: PlaybackProvider handles licensed stream resolution
            coverImageUrl = coverUrl,
            genre = "YouTube Music"
        )
    }

    private fun parseTwoRowItem(renderer: JSONObject): Track? {
        val titleObj = renderer.optJSONObject("title")
        val titleRuns = titleObj?.optJSONArray("runs")
        val title = if (titleRuns != null && titleRuns.length() > 0) {
            titleRuns.getJSONObject(0).optString("text", "")
        } else ""

        val navEndpoint = renderer.optJSONObject("navigationEndpoint")
        val watchEndpoint = navEndpoint?.optJSONObject("watchEndpoint")
        val videoId = watchEndpoint?.optString("videoId", "") ?: ""

        if (title.isBlank() || videoId.isBlank()) return null

        val subtitleObj = renderer.optJSONObject("subtitle")
        val subtitleRuns = subtitleObj?.optJSONArray("runs")
        var artist = "YouTube Music"
        if (subtitleRuns != null && subtitleRuns.length() > 0) {
            val firstSub = subtitleRuns.getJSONObject(0).optString("text", "").trim()
            if (firstSub.isNotBlank()) artist = firstSub
        }

        var coverUrl = ""
        val thumbRenderer = renderer.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")
        val thumbnails = thumbRenderer?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        if (thumbnails != null && thumbnails.length() > 0) {
            val lastThumb = thumbnails.getJSONObject(thumbnails.length() - 1)
            coverUrl = lastThumb.optString("url", "")
            if (coverUrl.startsWith("//")) {
                coverUrl = "https:$coverUrl"
            }
            coverUrl = coverUrl.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
        }

        if (coverUrl.isBlank()) {
            coverUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        return Track(
            id = videoId,
            title = title,
            artistName = artist,
            albumTitle = "YouTube Music",
            durationSeconds = 210,
            audioUrl = "",
            coverImageUrl = coverUrl,
            genre = "YouTube Music"
        )
    }

    private fun isDurationString(str: String): Boolean {
        return (str.contains(":") || str.contains(".")) && str.any { it.isDigit() }
    }

    private fun parseDurationSeconds(str: String): Int {
        return try {
            val clean = str.replace(".", ":")
            val parts = clean.split(":").mapNotNull { it.toIntOrNull() }
            when (parts.size) {
                1 -> parts[0]
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> 180
            }
        } catch (_: Exception) {
            180
        }
    }
}
