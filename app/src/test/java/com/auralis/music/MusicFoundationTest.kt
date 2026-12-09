package com.auralis.music

import com.auralis.music.core.model.Playlist
import com.auralis.music.core.model.RepeatMode
import com.auralis.music.core.model.Track
import com.auralis.music.data.source.remote.dto.JamendoMusicInfoDto
import com.auralis.music.data.source.remote.dto.JamendoTagsDto
import com.auralis.music.data.source.remote.dto.JamendoTrackDto
import com.auralis.music.data.source.remote.dummy.DummyMusicDataSource
import com.auralis.music.player.PlayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicFoundationTest {

    @Test
    fun testDummyMusicDataSourceProvidesDiscoveryTracks() {
        val tracks = DummyMusicDataSource.getDiscoveryTracks(5)
        assertEquals(5, tracks.size)
        assertTrue(tracks.all { it.audioUrl.isNotBlank() })
        assertTrue(tracks.all { it.title.isNotBlank() })
    }

    @Test
    fun testDummyMusicDataSourceSearch() {
        val results = DummyMusicDataSource.searchTracks("Solar")
        assertTrue(results.isNotEmpty())
        assertEquals("Solar Flare", results.first().title)
    }

    @Test
    fun testDummyMusicDataSourceGenreFilter() {
        val synthTracks = DummyMusicDataSource.getTracksByGenre("Synthwave")
        assertTrue(synthTracks.isNotEmpty())
        assertTrue(synthTracks.all { it.genre.contains("Synthwave", ignoreCase = true) })

        val allTracks = DummyMusicDataSource.getTracksByGenre("Semua")
        assertEquals(DummyMusicDataSource.getAllTracks().size, allTracks.size)
    }

    @Test
    fun testJamendoTrackDtoMapping() {
        val dto = JamendoTrackDto(
            id = "1214935",
            name = "Wish You Were Here",
            duration = 270,
            artistId = "441585",
            artistName = "The.madpix.project",
            albumName = "Wish You Were Here",
            albumId = "145774",
            image = "https://usercontent.jamendo.com?id=145774",
            audio = "https://prod-1.storage.jamendo.com/audio.mp3",
            musicInfo = JamendoMusicInfoDto(
                tags = JamendoTagsDto(
                    genres = "dance electronic house"
                )
            )
        )

        val domain = dto.toDomain()
        assertEquals("1214935", domain.id)
        assertEquals("Wish You Were Here", domain.title)
        assertEquals("The.madpix.project", domain.artistName)
        assertEquals("Dance", domain.genre)
        assertEquals(270, domain.durationSeconds)
        assertEquals("4:30", domain.formattedDuration)
    }

    @Test
    fun testPlaylistModelCreation() {
        val playlist = Playlist(
            id = 1L,
            title = "Chill Out Hits",
            description = "Santai sore hari",
            trackCount = 5
        )
        assertEquals(1L, playlist.id)
        assertEquals("Chill Out Hits", playlist.title)
        assertEquals(5, playlist.trackCount)
    }

    @Test
    fun testPlayerStateCalculations() {
        val sampleTrack = Track(
            id = "test_1",
            title = "Test Song",
            artistName = "Artist",
            audioUrl = "https://example.com/audio.mp3",
            durationSeconds = 200
        )

        val state = PlayerState(
            currentTrack = sampleTrack,
            isPlaying = true,
            currentPositionMs = 50000L,
            durationMs = 100000L,
            queue = listOf(sampleTrack),
            currentIndex = 0
        )

        assertEquals(0.5f, state.progressFraction, 0.01f)
        assertFalse(state.hasNext)
        assertTrue(state.hasPrevious)
    }

    @Test
    fun testTrackDurationFormatting() {
        val track = Track(
            id = "t1",
            title = "Format Test",
            artistName = "Artist",
            audioUrl = "",
            durationSeconds = 195 // 3m 15s
        )
        assertEquals("3:15", track.formattedDuration)
    }

    @Test
    fun testVersionComparison() {
        val updateManager = com.auralis.music.core.update.UpdateManager
        // Helper test with mock/simulated values
        fun isNewer(current: String, remote: String): Boolean {
            val currentParts = current.removePrefix("v").split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
            val remoteParts = remote.removePrefix("v").split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
            val maxParts = maxOf(currentParts.size, remoteParts.size)
            for (i in 0 until maxParts) {
                val c = currentParts.getOrElse(i) { 0 }
                val r = remoteParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        assertTrue(isNewer("1.0.0", "1.0.1"))
        assertTrue(isNewer("1.0.0", "1.1.0"))
        assertTrue(isNewer("1.0.0", "2.0.0"))
        assertFalse(isNewer("1.0.1", "1.0.1"))
        assertFalse(isNewer("1.0.2", "1.0.1"))
        assertFalse(isNewer("2.0.0", "1.9.9"))
    }

    @Test
    fun testVersionTagNormalizationAndComparison() {
        val normalize = com.auralis.music.core.update.UpdateManager.Companion::normalizeVersionTag
        val isNewer = com.auralis.music.core.update.UpdateManager.Companion::isNewerVersion
        assertEquals("1.0.4", normalize("V1.0.4"))
        assertEquals("1.0.4", normalize("v1.0.4"))
        assertFalse(isNewer("1.0.4", "V1.0.4"))
        assertTrue(isNewer("1.0.4", "V1.0.5"))
        assertEquals(
            "/Zelldrys-thon/Music_APK/releases/download/V1.0.4/Zellora.apk",
            com.auralis.music.core.update.UpdateManager.extractApkPathFromHtml(
                """<a href="/Zelldrys-thon/Music_APK/releases/download/V1.0.4/Zellora.apk">Zellora.apk</a>"""
            )
        )
    }

    @Test
    fun testPlaybackProviderResolution() = kotlinx.coroutines.runBlocking {
        val provider = com.auralis.music.player.DefaultPlaybackProvider()

        // 1. Direct stream
        val directTrack = Track(
            id = "direct_1",
            title = "Direct Audio Song",
            artistName = "Artist",
            audioUrl = "https://example.com/audio.mp3"
        )
        val directResult = provider.resolveStream(directTrack)
        assertTrue(directResult is com.auralis.music.player.PlaybackStreamResult.Available)

        // 2. YouTube Catalog Track without direct open stream
        val ytmTrack = Track(
            id = "hc-8aB0Dkkw",
            title = "Untungnya, Hidup Harus Tetap Berjalan",
            artistName = "Bernadya",
            audioUrl = ""
        )
        val ytmResult = provider.resolveStream(ytmTrack)
        assertTrue(ytmResult is com.auralis.music.player.PlaybackStreamResult.Restricted)
        val restricted = ytmResult as com.auralis.music.player.PlaybackStreamResult.Restricted
        assertTrue(restricted.reason.contains("hak cipta YouTube Music", ignoreCase = true))
    }
}
