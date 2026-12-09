package com.auralis.music.data.repository

import android.util.LruCache
import com.auralis.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

data class LyricLine(
    val timeMs: Long,
    val text: String
)

sealed class LyricsResult {
    data class Available(
        val lines: List<LyricLine>,
        val isSynced: Boolean
    ) : LyricsResult()

    data object NotFound : LyricsResult()
}

class LyricsRepository(private val okHttpClient: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cache = LruCache<String, LyricsResult>(24)

    suspend fun getLyrics(track: Track): LyricsResult {
        cache.get(track.id)?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val cleanTitle = cleanQuery(track.title)
                val cleanArtist = cleanQuery(track.artistName)

                // 1. Direct lookup on lrclib.net
                val directUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                    .addQueryParameter("artist_name", cleanArtist)
                    .addQueryParameter("track_name", cleanTitle)
                    .build()

                val directObj = fetchJsonObject(directUrl.toString())
                if (directObj != null) {
                    parseLyricsObject(directObj)?.let { res ->
                        cache.put(track.id, res)
                        return@withContext res
                    }
                }

                // 2. Fallback search on lrclib.net
                val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", "$cleanArtist $cleanTitle".trim())
                    .build()

                val searchArr = fetchJsonArray(searchUrl.toString())
                if (searchArr != null && searchArr.isNotEmpty()) {
                    val firstObj = searchArr.firstOrNull() as? JsonObject
                    if (firstObj != null) {
                        parseLyricsObject(firstObj)?.let { res ->
                            cache.put(track.id, res)
                            return@withContext res
                        }
                    }
                }

                cache.put(track.id, LyricsResult.NotFound)
                LyricsResult.NotFound
            } catch (_: Exception) {
                LyricsResult.NotFound
            }
        }
    }

    private fun fetchJsonObject(url: String): JsonObject? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ZelloraMusic/1.0")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            return json.parseToJsonElement(body) as? JsonObject
        }
    }

    private fun fetchJsonArray(url: String): JsonArray? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ZelloraMusic/1.0")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            return json.parseToJsonElement(body) as? JsonArray
        }
    }

    private fun parseLyricsObject(obj: JsonObject): LyricsResult? {
        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
        if (!synced.isNullOrBlank()) {
            val lines = parseLrc(synced)
            if (lines.isNotEmpty()) {
                return LyricsResult.Available(lines = lines, isSynced = true)
            }
        }

        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
        if (!plain.isNullOrBlank()) {
            val lines = plain.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { LyricLine(timeMs = 0L, text = it) }
            if (lines.isNotEmpty()) {
                return LyricsResult.Available(lines = lines, isSynced = false)
            }
        }
        return null
    }

    private fun cleanQuery(raw: String): String {
        return raw
            .replace(Regex("\\(.*?\\)|\\[.*?]"), "")
            .replace(Regex("(?i)\\b(official|video|lyric|lyrics|audio|mv|hd|4k)\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    companion object {
        private val LRC_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)")

        fun parseLrc(lrc: String): List<LyricLine> {
            val result = mutableListOf<LyricLine>()
            for (rawLine in lrc.lines()) {
                val match = LRC_REGEX.find(rawLine.trim()) ?: continue
                val mins = match.groupValues[1].toLongOrNull() ?: 0L
                val secs = match.groupValues[2].toLongOrNull() ?: 0L
                val fracStr = match.groupValues[3]
                val millis = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    result.add(LyricLine((mins * 60_000L) + (secs * 1_000L) + millis, text))
                }
            }
            return result.sortedBy { it.timeMs }
        }
    }
}
