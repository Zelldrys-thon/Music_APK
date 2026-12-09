package com.auralis.music.data.repository

import com.auralis.music.core.model.Track
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackFilterTest {

    @Test
    fun isIndividualArtistTrack_rejectsCompilationsAndLongMixes() {
        val compilation = Track(
            id = "1",
            title = "KUMPULAN LAGU TERHITS & VIRAL SPOTIFY TIKTOK - POP INDONESIA TERBAIK 2026",
            artistName = "StarHits Music",
            durationSeconds = 3600
        )
        val reuploadMix = Track(
            id = "2",
            title = "Top Hits Spotify Indonesia 2026 | Lagu Terbaru",
            artistName = "Saira Fvnky",
            durationSeconds = 240
        )
        val realTrack = Track(
            id = "3",
            title = "Hati-Hati di Jalan",
            artistName = "Tulus",
            durationSeconds = 242
        )

        assertFalse(ProviderMusicRepositoryImpl.isIndividualArtistTrack(compilation))
        assertFalse(ProviderMusicRepositoryImpl.isIndividualArtistTrack(reuploadMix))
        assertTrue(ProviderMusicRepositoryImpl.isIndividualArtistTrack(realTrack))
    }
}
