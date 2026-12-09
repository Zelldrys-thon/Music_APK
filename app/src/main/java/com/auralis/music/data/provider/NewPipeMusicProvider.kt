package com.auralis.music.data.provider

import com.auralis.music.core.model.Album
import com.auralis.music.core.model.Artist
import com.auralis.music.core.model.PlaybackInfo
import com.auralis.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Implementasi MusicProvider menggunakan NewPipeExtractor.
 * Berperan sebagai provider modular untuk pencarian metadata dan evaluasi audio stream.
 */
class NewPipeMusicProvider(
    private val okHttpClient: OkHttpClient
) : MusicProvider {

    override val providerName: String = "NewPipeExtractor"

    init {
        ensureInitialized(okHttpClient)
    }

    override suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        try {
            val ytService = ServiceList.YouTube
            val searchExtractor = ytService.getSearchExtractor(
                trimmed,
                listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                ""
            )
            searchExtractor.fetchPage()

            val items = searchExtractor.initialPage.items
            items.filterIsInstance<StreamInfoItem>().map { item ->
                val videoId = extractVideoId(item.url)
                val duration = if (item.duration > 0) item.duration.toInt() else 0
                val cover = item.thumbnails.firstOrNull()?.url ?: ""

                val artist = item.uploaderName ?: "Unknown Artist"
                Track(
                    id = videoId,
                    title = Track.cleanTitle(item.name ?: "Unknown Title", artist),
                    artistName = artist,
                    albumTitle = "",
                    durationSeconds = duration,
                    audioUrl = "",
                    coverImageUrl = cover,
                    releaseDate = "",
                    genre = "Various",
                    playCount = item.viewCount,
                    isFavorite = false,
                    source = providerName,
                    playbackInfo = null
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    override suspend fun getTrackDetails(trackIdOrUrl: String): Track? = withContext(Dispatchers.IO) {
        val fullUrl = if (trackIdOrUrl.startsWith("http://") || trackIdOrUrl.startsWith("https://")) {
            trackIdOrUrl
        } else {
            "https://www.youtube.com/watch?v=$trackIdOrUrl"
        }

        try {
            val ytService = ServiceList.YouTube
            val streamExtractor = ytService.getStreamExtractor(fullUrl)
            val videoId = extractVideoId(fullUrl)

            try {
                streamExtractor.fetchPage()
                val audioStreams = streamExtractor.audioStreams ?: emptyList()
                val bestAudio = audioStreams.maxByOrNull { it.bitrate }

                val streamUrl = bestAudio?.content ?: ""
                val mimeType = bestAudio?.format?.mimeType ?: "audio/mp4"
                val isAvailable = streamUrl.isNotBlank()

                val playback = PlaybackInfo(
                    streamUrl = streamUrl,
                    mimeType = mimeType,
                    bitrate = bestAudio?.bitrate ?: 0,
                    isStreamAvailable = isAvailable,
                    statusMessage = if (isAvailable) "Tersedia" else "Stream audio tidak ditemukan dalam format terbuka"
                )

                val artist = streamExtractor.uploaderName ?: "Unknown Artist"
                Track(
                    id = videoId,
                    title = Track.cleanTitle(streamExtractor.name ?: "Unknown Title", artist),
                    artistName = artist,
                    albumTitle = "",
                    durationSeconds = streamExtractor.length.toInt(),
                    audioUrl = streamUrl,
                    coverImageUrl = streamExtractor.thumbnails.firstOrNull()?.url ?: "",
                    releaseDate = streamExtractor.textualUploadDate ?: "",
                    genre = "Music",
                    playCount = streamExtractor.viewCount,
                    isFavorite = false,
                    source = providerName,
                    playbackInfo = playback
                )
            } catch (e: Exception) {
                // Jangan crash dan jangan membuat URL palsu jika library tidak dapat mengekstrak stream
                val playback = PlaybackInfo(
                    streamUrl = "",
                    isStreamAvailable = false,
                    statusMessage = "Stream tidak tersedia dari provider: ${e.message ?: "Restriksi YouTube"}"
                )

                Track(
                    id = videoId,
                    title = "Lagu ($videoId)",
                    artistName = "Artis",
                    albumTitle = "",
                    durationSeconds = 0,
                    audioUrl = "",
                    coverImageUrl = "",
                    releaseDate = "",
                    genre = "Music",
                    isFavorite = false,
                    source = providerName,
                    playbackInfo = playback
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun getArtist(artistIdOrUrl: String): Artist? = withContext(Dispatchers.IO) {
        val fullUrl = if (artistIdOrUrl.startsWith("http://") || artistIdOrUrl.startsWith("https://")) {
            artistIdOrUrl
        } else {
            "https://www.youtube.com/channel/$artistIdOrUrl"
        }

        try {
            val ytService = ServiceList.YouTube
            val channelExtractor = ytService.getChannelExtractor(fullUrl)
            channelExtractor.fetchPage()

            val avatar = channelExtractor.avatars?.firstOrNull()?.url ?: ""

            Artist(
                id = channelExtractor.id ?: artistIdOrUrl,
                name = channelExtractor.name ?: "Unknown Artist",
                imageUrl = avatar,
                trackCount = 0
            )
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun getAlbum(albumIdOrUrl: String): Album? = withContext(Dispatchers.IO) {
        val fullUrl = if (albumIdOrUrl.startsWith("http://") || albumIdOrUrl.startsWith("https://")) {
            albumIdOrUrl
        } else {
            "https://www.youtube.com/playlist?list=$albumIdOrUrl"
        }

        try {
            val ytService = ServiceList.YouTube
            val playlistExtractor = ytService.getPlaylistExtractor(fullUrl)
            playlistExtractor.fetchPage()

            val cover = playlistExtractor.thumbnails?.firstOrNull()?.url ?: ""

            Album(
                id = playlistExtractor.id ?: albumIdOrUrl,
                name = playlistExtractor.name ?: "Unknown Album",
                artistName = playlistExtractor.uploaderName ?: "Unknown Artist",
                coverImageUrl = cover,
                releaseDate = ""
            )
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun getPlaylist(playlistIdOrUrl: String): List<Track> = withContext(Dispatchers.IO) {
        val fullUrl = if (playlistIdOrUrl.startsWith("http://") || playlistIdOrUrl.startsWith("https://")) {
            playlistIdOrUrl
        } else {
            "https://www.youtube.com/playlist?list=$playlistIdOrUrl"
        }

        try {
            val ytService = ServiceList.YouTube
            val playlistExtractor = ytService.getPlaylistExtractor(fullUrl)
            playlistExtractor.fetchPage()

            val items = playlistExtractor.initialPage.items
            items.filterIsInstance<StreamInfoItem>().map { item ->
                Track(
                    id = extractVideoId(item.url),
                    title = item.name ?: "Unknown Title",
                    artistName = item.uploaderName ?: playlistExtractor.uploaderName ?: "Unknown Artist",
                    albumTitle = playlistExtractor.name ?: "",
                    durationSeconds = if (item.duration > 0) item.duration.toInt() else 0,
                    audioUrl = "",
                    coverImageUrl = item.thumbnails.firstOrNull()?.url ?: "",
                    releaseDate = "",
                    genre = "Playlist",
                    playCount = item.viewCount,
                    isFavorite = false,
                    source = providerName,
                    playbackInfo = null
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun extractVideoId(url: String): String {
        return when {
            url.contains("v=") -> url.substringAfter("v=").substringBefore("&")
            url.contains("youtu.be/") -> url.substringAfter("youtu.be/").substringBefore("?")
            else -> url
        }
    }

    companion object {
        private val isInitialized = AtomicBoolean(false)

        fun ensureInitialized(client: OkHttpClient) {
            if (isInitialized.compareAndSet(false, true)) {
                try {
                    NewPipe.init(OkHttpDownloader(client))
                } catch (e: Exception) {
                    // Jika sudah terinisialisasi sebelumnya
                }
            }
        }
    }

    private class OkHttpDownloader(private val client: OkHttpClient) : Downloader() {
        @Throws(IOException::class)
        override fun execute(request: Request): Response {
            val builder = okhttp3.Request.Builder()
                .url(request.url())
                .method(
                    request.httpMethod(),
                    request.dataToSend()?.let { it.toRequestBody(null) }
                )

            request.headers().forEach { (key, values) ->
                values.forEach { builder.addHeader(key, it) }
            }

            val call = client.newCall(builder.build())
            val response = call.execute()

            val body = response.body?.string() ?: ""
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                body,
                response.request.url.toString()
            )
        }
    }
}
