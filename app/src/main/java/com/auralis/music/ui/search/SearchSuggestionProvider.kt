package com.auralis.music.ui.search

import com.auralis.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SearchSuggestionProvider {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchSuggestions(
        query: String,
        localTracks: List<Track> = emptyList(),
        maxItems: Int = 5
    ): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()

        val results = linkedSetOf<String>()

        // 1. Instant local matches from Beranda / cached tracks
        val lower = clean.lowercase()
        localTracks.forEach { track ->
            val titleMatch = track.title.lowercase().contains(lower)
            val artistMatch = track.artistName.lowercase().contains(lower)
            if (titleMatch || artistMatch) {
                val label = if (track.title.lowercase().startsWith(track.artistName.lowercase())) {
                    track.title
                } else {
                    "${track.artistName} ${track.title}"
                }.replace(Regex("\\s*\\(.*?\\)"), "").trim()
                if (label.isNotBlank()) results.add(label)
            }
        }

        // 2. Live fast YouTube/Google music autocomplete suggestions
        try {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$encoded")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val root = JSONArray(body)
                    val arr = root.optJSONArray(1)
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i).trim()
                            if (item.isNotBlank() && !item.equals(clean, ignoreCase = true)) {
                                results.add(item)
                            }
                            if (results.size >= maxItems) break
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        results.take(maxItems)
    }
}
