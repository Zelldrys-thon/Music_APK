package com.auralis.music.ui.beranda

import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import org.junit.Assert.assertEquals
import org.junit.Test

class RecommendationRankingTest {

    @Test
    fun rankByMostListenedGlobally_sortsDescendingByListenerCount() {
        val midHit = Track(id = "a", title = "A", artistName = "Artist A", playCount = 4_200_000L, durationSeconds = 200)
        val lowHit = Track(id = "b", title = "B", artistName = "Artist B", playCount = 120_000L, durationSeconds = 210)
        val megaHit = Track(id = "c", title = "C", artistName = "Artist C", playCount = 185_000_000L, durationSeconds = 240)
        val uncounted = Track(id = "d", title = "D", artistName = "Artist D", playCount = 0L, durationSeconds = 190)

        val ranked = BerandaViewModel.rankByMostListenedGlobally(
            Resource.Success(listOf(midHit, lowHit, megaHit, uncounted))
        ) as Resource.Success

        assertEquals(listOf("c", "a", "b", "d"), ranked.data.map { it.id })
    }
}
