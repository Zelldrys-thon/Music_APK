package com.auralis.music

import com.auralis.music.core.model.PlaybackInfo
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.data.provider.NewPipeMusicProvider
import com.auralis.music.data.repository.ProviderMusicRepositoryImpl
import com.auralis.music.data.source.local.dao.FavoriteDao
import com.auralis.music.player.PlaybackAdapter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class NewPipeMusicProviderTest {

    private lateinit var okHttpClient: OkHttpClient
    private lateinit var provider: NewPipeMusicProvider
    private lateinit var fakeFavoriteDao: FavoriteDao
    private lateinit var repository: ProviderMusicRepositoryImpl

    @Before
    fun setup() {
        okHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        provider = NewPipeMusicProvider(okHttpClient)

        fakeFavoriteDao = object : FavoriteDao {
            private val favs = mutableSetOf<String>()
            override suspend fun isFavorite(trackId: String): Boolean = favs.contains(trackId)
            override fun isFavoriteFlow(trackId: String): kotlinx.coroutines.flow.Flow<Boolean> {
                return kotlinx.coroutines.flow.flowOf(favs.contains(trackId))
            }
            override suspend fun insertFavorite(track: com.auralis.music.data.source.local.entity.FavoriteTrackEntity) {
                favs.add(track.trackId)
            }
            override suspend fun deleteFavorite(trackId: String) {
                favs.remove(trackId)
            }
            override fun getAllFavorites(): kotlinx.coroutines.flow.Flow<List<com.auralis.music.data.source.local.entity.FavoriteTrackEntity>> {
                return kotlinx.coroutines.flow.flowOf(emptyList())
            }
        }

        repository = ProviderMusicRepositoryImpl(provider, fakeFavoriteDao)
    }

    @Test
    fun testSearchJudika() = runBlocking {
        println("Testing search: Judika")
        val results = provider.search("Judika")
        println("Results count: ${results.size}")
        assertTrue("Hasil pencarian Judika harus ada", results.isNotEmpty())
        val first = results.first()
        println("First track: ${first.title} by ${first.artist}")
        assertEquals("NewPipeExtractor", first.source)
        assertTrue(first.id.isNotBlank())
        assertTrue(first.title.isNotBlank())
    }

    @Test
    fun testSearchBernadya() = runBlocking {
        println("Testing search: Bernadya")
        val results = provider.search("Bernadya")
        println("Results count: ${results.size}")
        assertTrue("Hasil pencarian Bernadya harus ada", results.isNotEmpty())
        val first = results.first()
        println("First track: ${first.title} by ${first.artist}")
        assertEquals("NewPipeExtractor", first.source)
        assertTrue(first.id.isNotBlank())
    }

    @Test
    fun testSearchSialTakSegampangItu() = runBlocking {
        println("Testing search: Sial Tak Segampang Itu")
        val results = provider.search("Sial Tak Segampang Itu")
        println("Results count: ${results.size}")
        assertTrue("Hasil pencarian Sial Tak Segampang Itu harus ada", results.isNotEmpty())
        val first = results.first()
        println("First track: ${first.title} by ${first.artist}")
        assertEquals("NewPipeExtractor", first.source)
    }

    @Test
    fun testSearchInternationalArtist() = runBlocking {
        println("Testing search: Ed Sheeran")
        val results = provider.search("Ed Sheeran")
        println("Results count: ${results.size}")
        assertTrue("Hasil pencarian artis internasional harus ada", results.isNotEmpty())
    }

    @Test
    fun testSearchEmptyQuery() = runBlocking {
        val results = provider.search("")
        assertEquals("Pencarian kosong harus mengembalikan list kosong", 0, results.size)
    }

    @Test
    fun testSearchNotFound() = runBlocking {
        val results = provider.search("qowieuryqoiweury1239847192384791283749182374")
        assertEquals(0, results.size)
    }

    @Test
    fun testTrackModelMapping() {
        val track = Track(
            id = "test123",
            title = "Test Song",
            artistName = "Test Artist",
            albumTitle = "Test Album",
            durationSeconds = 240,
            coverImageUrl = "https://example.com/cover.jpg",
            source = "NewPipeExtractor",
            playbackInfo = PlaybackInfo(
                streamUrl = "https://example.com/audio.m4a",
                mimeType = "audio/mp4",
                bitrate = 128000,
                isStreamAvailable = true,
                statusMessage = "Tersedia"
            )
        )

        assertEquals("test123", track.id)
        assertEquals("Test Song", track.title)
        assertEquals("Test Artist", track.artist)
        assertEquals("Test Album", track.album)
        assertEquals("https://example.com/cover.jpg", track.thumbnailUrl)
        assertEquals(240, track.duration)
        assertEquals("4:00", track.formattedDuration)
        assertEquals("NewPipeExtractor", track.source)
        assertNotNull(track.playbackInfo)
        assertTrue(track.playbackInfo!!.isStreamAvailable)
    }

    @Test
    fun testExtractRealStream() = runBlocking {
        val search = provider.search("Sial Mahalini")
        val first = search.firstOrNull()
        if (first != null) {
            println("Extracting stream for: ${first.title} (${first.id})")
            val details = provider.getTrackDetails(first.id)
            assertNotNull(details)
            println("Stream available: ${details?.playbackInfo?.isStreamAvailable}")
            println("Stream status: ${details?.playbackInfo?.statusMessage}")
            println("Stream URL length: ${details?.playbackInfo?.streamUrl?.length}")
        }
    }

    @Test
    fun testPlaybackAdapterAvailable() {
        val track = Track(
            id = "test123",
            title = "Test Song",
            artistName = "Test Artist",
            playbackInfo = PlaybackInfo(
                streamUrl = "https://example.com/audio.m4a",
                mimeType = "audio/mp4",
                isStreamAvailable = true
            )
        )

        val mediaItem = PlaybackAdapter.toMediaItem(track)
        assertNotNull("MediaItem harus berhasil dibuat jika stream tersedia", mediaItem)
        assertEquals("test123", mediaItem?.mediaId)
    }

    @Test
    fun testPlaybackAdapterUnavailable() {
        val track = Track(
            id = "test123",
            title = "Protected Song",
            artistName = "Test Artist",
            audioUrl = "",
            playbackInfo = PlaybackInfo(
                streamUrl = "",
                isStreamAvailable = false,
                statusMessage = "Stream tidak tersedia dari provider"
            )
        )

        val mediaItem = PlaybackAdapter.toMediaItem(track)
        assertNull("MediaItem harus null jika stream tidak tersedia (jangan buat data palsu)", mediaItem)
    }

    @Test
    fun testRepositoryIntegration() = runBlocking {
        val flow = repository.searchTracks("Bernadya")
        // Collect first emission after Loading (skip loading if needed)
        var result: Resource<List<Track>>? = null
        flow.collect { res ->
            if (res !is Resource.Loading) {
                result = res
            }
        }

        assertNotNull(result)
        assertTrue("Repository harus mengembalikan Resource.Success", result is Resource.Success)
        val list = (result as Resource.Success).data
        assertTrue("Data track tidak boleh kosong", list.isNotEmpty())
        println("Repository searchTracks returned ${list.size} tracks successfully")
    }
}
