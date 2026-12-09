package com.auralis.music.data.offline

import android.content.Context
import android.net.Uri
import com.auralis.music.core.model.Track
import com.auralis.music.data.provider.MusicProvider
import com.auralis.music.player.DefaultPlaybackProvider
import com.auralis.music.player.PlaybackStreamResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Manages real offline audio caching for playlist tracks inside app-private storage.
 * Downloaded tracks play directly from local files via DefaultPlaybackProvider without internet.
 */
class OfflineTrackManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val musicProvider: MusicProvider
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val offlineDir = File(context.applicationContext.filesDir, "offline_tracks").apply {
        if (!exists()) mkdirs()
    }
    private val prefs = context.applicationContext.getSharedPreferences(
        "zellora_offline_prefs",
        Context.MODE_PRIVATE
    )

    private val streamResolver = DefaultPlaybackProvider(musicProvider = musicProvider, offlineTrackManager = null)

    private val _offlineTrackIds = MutableStateFlow(loadSavedOfflineIds())
    val offlineTrackIds: StateFlow<Set<String>> = _offlineTrackIds.asStateFlow()

    private val _downloadingTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingTrackIds: StateFlow<Set<String>> = _downloadingTrackIds.asStateFlow()

    private fun safeFileName(trackId: String): String {
        val sanitized = trackId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return "$sanitized.audio"
    }

    private fun trackFile(trackId: String): File = File(offlineDir, safeFileName(trackId))

    private fun loadSavedOfflineIds(): Set<String> {
        val saved = prefs.getStringSet(KEY_IDS, emptySet()) ?: emptySet()
        return saved.filter { id ->
            val f = trackFile(id)
            f.exists() && f.length() > 1024L
        }.toSet()
    }

    private fun persistOfflineIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_IDS, ids).apply()
    }

    fun isOfflineAvailable(trackId: String): Boolean {
        val f = trackFile(trackId)
        return f.exists() && f.length() > 1024L
    }

    fun getOfflineFileUri(trackId: String): String? {
        val f = trackFile(trackId)
        return if (f.exists() && f.length() > 1024L) {
            Uri.fromFile(f).toString()
        } else {
            null
        }
    }

    fun enqueueDownload(track: Track, onComplete: ((Boolean) -> Unit)? = null) {
        if (isOfflineAvailable(track.id) || _downloadingTrackIds.value.contains(track.id)) {
            onComplete?.invoke(isOfflineAvailable(track.id))
            return
        }
        scope.launch {
            val ok = downloadTrack(track)
            withContext(Dispatchers.Main) {
                onComplete?.invoke(ok)
            }
        }
    }

    fun downloadAll(tracks: List<Track>, onFinished: ((Int, Int) -> Unit)? = null) {
        scope.launch {
            var successCount = 0
            for (track in tracks) {
                if (isOfflineAvailable(track.id)) {
                    successCount++
                } else if (downloadTrack(track)) {
                    successCount++
                }
            }
            withContext(Dispatchers.Main) {
                onFinished?.invoke(successCount, tracks.size)
            }
        }
    }

    suspend fun downloadTrack(track: Track): Boolean = withContext(Dispatchers.IO) {
        if (track.id.isBlank()) return@withContext false
        if (isOfflineAvailable(track.id)) {
            _offlineTrackIds.update { it + track.id }
            return@withContext true
        }

        _downloadingTrackIds.update { it + track.id }
        val tmpFile = File(offlineDir, "${safeFileName(track.id)}.tmp")
        val destFile = trackFile(track.id)

        try {
            val streamRes = streamResolver.resolveStream(track)
            if (streamRes !is PlaybackStreamResult.Available || streamRes.streamUrl.isBlank()) {
                return@withContext false
            }

            val req = Request.Builder()
                .url(streamRes.streamUrl)
                .header("User-Agent", "Mozilla/5.0")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val body = resp.body ?: return@withContext false
                body.byteStream().use { input ->
                    tmpFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }

            if (tmpFile.exists() && tmpFile.length() > 1024L) {
                if (destFile.exists()) destFile.delete()
                if (tmpFile.renameTo(destFile)) {
                    val updated = _offlineTrackIds.value + track.id
                    _offlineTrackIds.value = updated
                    persistOfflineIds(updated)
                    return@withContext true
                }
            }
            false
        } catch (_: Exception) {
            if (tmpFile.exists()) tmpFile.delete()
            false
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
            _downloadingTrackIds.update { it - track.id }
        }
    }

    fun removeOfflineTrack(trackId: String) {
        val f = trackFile(trackId)
        if (f.exists()) f.delete()
        val updated = _offlineTrackIds.value - trackId
        _offlineTrackIds.value = updated
        persistOfflineIds(updated)
    }

    companion object {
        private const val KEY_IDS = "offline_track_ids"
    }
}
