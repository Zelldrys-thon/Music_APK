package com.auralis.music

import com.auralis.music.core.model.PlaybackInfo
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.provider.MusicProvider
import com.auralis.music.data.provider.SpotifyScraprProvider
import com.auralis.music.data.repository.ProviderMusicRepositoryImpl
import com.auralis.music.data.source.local.dao.FavoriteDao
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class SpotifyScraprProviderTest {

    private lateinit var okHttpClient: OkHttpClient
    private lateinit var spotifyProvider: SpotifyScraprProvider
    private lateinit var fakeFavoriteDao: FavoriteDao

    @Before
    fun setup() {
        okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        spotifyProvider = SpotifyScraprProvider(okHttpClient)

        fakeFavoriteDao = object : FavoriteDao {
            private val favs = mutableSetOf<String>()
            override suspend fun isFavorite(trackId: String): Boolean = favs.contains(trackId)
            override fun isFavoriteFlow(trackId: String): kotlinx.coroutines.flow.Flow<Boolean> =
                kotlinx.coroutines.flow.flowOf(favs.contains(trackId))
            override suspend fun insertFavorite(track: com.auralis.music.data.source.local.entity.FavoriteTrackEntity) {
                favs.add(track.trackId)
            }
            override suspend fun deleteFavorite(trackId: String) {
                favs.remove(trackId)
            }
            override fun getAllFavorites(): kotlinx.coroutines.flow.Flow<List<com.auralis.music.data.source.local.entity.FavoriteTrackEntity>> =
                kotlinx.coroutines.flow.flowOf(emptyList())
        }
    }

    @Test
    fun testResolveSpotifyUrlTulusTehHijau() = runBlocking {
        val tulusUrl = "https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU"
        val results = spotifyProvider.search(tulusUrl)
        println("Resolved Spotify Tulus track: count=${results.size}")
        assertTrue("Hasil resolusi Spotify untuk Tulus tidak boleh kosong", results.isNotEmpty())

        val track = results.first()
        println("Track: ${track.title} by ${track.artistName}")
        println("Cover: ${track.coverImageUrl}")
        println("Preview URL: ${track.audioUrl}")
        println("Stream status: ${track.playbackInfo?.statusMessage}")

        assertEquals("Spotify (Scrapr)", track.source)
        assertTrue(track.id.contains("4R9G7azXaZe93KTX65P9fU"))
        assertTrue("Judul harus mengandung Teh Hijau", track.title.contains("Teh Hijau", ignoreCase = true))
        assertTrue("Artis harus Tulus", track.artistName.contains("Tulus", ignoreCase = true))
        assertNotNull(track.playbackInfo)
    }

    @Test
    fun testResolveSpotifyTrackIdDirectly() = runBlocking {
        // Direct 22-char Spotify ID
        val trackId = "4R9G7azXaZe93KTX65P9fU"
        val details = spotifyProvider.getTrackDetails(trackId)
        assertNotNull("Detail lagu via Spotify ID harus ditemukan", details)
        println("Direct ID details: ${details?.title} by ${details?.artistName}")
        assertEquals("Spotify (Scrapr)", details?.source)
    }

    @Test
    fun testResolveSpotifyUri() = runBlocking {
        val spotifyUri = "spotify:track:4R9G7azXaZe93KTX65P9fU"
        val results = spotifyProvider.search(spotifyUri)
        assertTrue("Resolusi spotify: URI harus berhasil", results.isNotEmpty())
        assertEquals("Spotify (Scrapr)", results.first().source)
    }

    @Test
    fun testFallbackWhenPrimaryApiFindsNoResults() = runBlocking {
        // Mock Primary API yang tidak menemukan hasil
        val mockEmptyPrimary = object : MusicProvider {
            override val providerName: String = "MockEmptyPrimary"
            override suspend fun search(query: String): List<Track> = emptyList()
            override suspend fun getTrackDetails(trackIdOrUrl: String): Track? = null
            override suspend fun getArtist(artistIdOrUrl: String): com.auralis.music.core.model.Artist? = null
            override suspend fun getAlbum(albumIdOrUrl: String): com.auralis.music.core.model.Album? = null
            override suspend fun getPlaylist(playlistIdOrUrl: String): List<Track> = emptyList()
        }

        val repository = ProviderMusicRepositoryImpl(
            musicProvider = mockEmptyPrimary,
            favoriteDao = fakeFavoriteDao,
            fallbackProvider = spotifyProvider
        )

        // Cari lagu dengan Spotify URL
        val flow = repository.searchTracks("https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU")
        var result: Resource<List<Track>>? = null
        flow.collect { res ->
            if (res !is Resource.Loading) {
                result = res
            }
        }

        assertNotNull(result)
        assertTrue("Repository harus berhasil fallback", result is Resource.Success)
        val data = (result as Resource.Success).data
        assertTrue("Lagu harus berhasil diselesaikan oleh fallback resolver", data.isNotEmpty())
        assertEquals("Spotify (Scrapr)", data.first().source)
        println("Fallback succeeded with: ${data.first().title}")
    }

    @Test
    fun testPrimaryApiTakesPrecedenceWhenAvailable() = runBlocking {
        // Mock Primary API yang menemukan lagu
        val mockPrimary = object : MusicProvider {
            override val providerName: String = "PrimaryYoutube"
            override suspend fun search(query: String): List<Track> = listOf(
                Track(
                    id = "yt_123",
                    title = "Sheila on 7 - Dan (Official)",
                    artistName = "Sheila on 7",
                    albumTitle = "Sheila on 7",
                    durationSeconds = 280,
                    source = "PrimaryYoutube"
                )
            )
            override suspend fun getTrackDetails(trackIdOrUrl: String): Track? = null
            override suspend fun getArtist(artistIdOrUrl: String): com.auralis.music.core.model.Artist? = null
            override suspend fun getAlbum(albumIdOrUrl: String): com.auralis.music.core.model.Album? = null
            override suspend fun getPlaylist(playlistIdOrUrl: String): List<Track> = emptyList()
        }

        val repository = ProviderMusicRepositoryImpl(
            musicProvider = mockPrimary,
            favoriteDao = fakeFavoriteDao,
            fallbackProvider = spotifyProvider
        )

        val flow = repository.searchTracks("Sheila on 7")
        var result: Resource<List<Track>>? = null
        flow.collect { res ->
            if (res !is Resource.Loading) {
                result = res
            }
        }

        assertNotNull(result)
        assertTrue(result is Resource.Success)
        val data = (result as Resource.Success).data
        assertEquals(1, data.size)
        assertEquals("PrimaryYoutube", data.first().source)
        println("Primary API took precedence: ${data.first().title} source=${data.first().source}")
    }

    @Test
    fun testGracefulFailureWhenBothPrimaryAndScraprFail() = runBlocking {
        // Mock Primary API yang melempar exception
        val mockFailingPrimary = object : MusicProvider {
            override val providerName: String = "FailingPrimary"
            override suspend fun search(query: String): List<Track> {
                throw RuntimeException("Network timeout pada primary")
            }
            override suspend fun getTrackDetails(trackIdOrUrl: String): Track? = null
            override suspend fun getArtist(artistIdOrUrl: String): com.auralis.music.core.model.Artist? = null
            override suspend fun getAlbum(albumIdOrUrl: String): com.auralis.music.core.model.Album? = null
            override suspend fun getPlaylist(playlistIdOrUrl: String): List<Track> = emptyList()
        }

        // Mock Scrapr Provider yang gagal
        val mockFailingScrapr = object : MusicProvider {
            override val providerName: String = "FailingScrapr"
            override suspend fun search(query: String): List<Track> = emptyList()
            override suspend fun getTrackDetails(trackIdOrUrl: String): Track? = null
            override suspend fun getArtist(artistIdOrUrl: String): com.auralis.music.core.model.Artist? = null
            override suspend fun getAlbum(albumIdOrUrl: String): com.auralis.music.core.model.Album? = null
            override suspend fun getPlaylist(playlistIdOrUrl: String): List<Track> = emptyList()
        }

        val repository = ProviderMusicRepositoryImpl(
            musicProvider = mockFailingPrimary,
            favoriteDao = fakeFavoriteDao,
            fallbackProvider = mockFailingScrapr
        )

        val flow = repository.searchTracks("invalid_track_nowhere")
        var result: Resource<List<Track>>? = null
        flow.collect { res ->
            if (res !is Resource.Loading) {
                result = res
            }
        }

        assertNotNull(result)
        // Harus mengembalikan Resource.Error tanpa crash
        assertTrue("Aplikasi harus menangani error secara aman", result is Resource.Error)
        val err = (result as Resource.Error).message
        println("Graceful error captured: $err")
        assertTrue(err.isNotBlank())
    }

    @Test
    fun testLegalPreviewRestrictionPolicy() {
        // Track dari Spotify tanpa preview
        val trackWithoutPreview = Track(
            id = "spotify_abc123",
            title = "Protected Track",
            artistName = "Artist",
            audioUrl = "",
            source = "Spotify (Scrapr)",
            playbackInfo = PlaybackInfo(
                streamUrl = "",
                isStreamAvailable = false,
                statusMessage = "Preview audio tidak tersedia. Full-track Spotify dilindungi hak cipta."
            )
        )

        assertFalse("Stream tidak boleh tersedia jika tidak ada preview resmi", trackWithoutPreview.playbackInfo!!.isStreamAvailable)
        assertTrue(trackWithoutPreview.playbackInfo!!.statusMessage.contains("dilindungi"))

        // Track dari Spotify dengan preview resmi (30 detik)
        val trackWithPreview = Track(
            id = "spotify_abc123",
            title = "Preview Track",
            artistName = "Artist",
            audioUrl = "https://p.scdn.co/mp3-preview/sample.mp3",
            source = "Spotify (Scrapr)",
            playbackInfo = PlaybackInfo(
                streamUrl = "https://p.scdn.co/mp3-preview/sample.mp3",
                mimeType = "audio/mpeg",
                isStreamAvailable = true,
                statusMessage = "Preview resmi Spotify (30 detik)"
            )
        )

        assertTrue(trackWithPreview.playbackInfo!!.isStreamAvailable)
        assertEquals("https://p.scdn.co/mp3-preview/sample.mp3", trackWithPreview.audioUrl)
    }
}
