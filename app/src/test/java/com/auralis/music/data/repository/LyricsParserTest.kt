package com.auralis.music.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsParserTest {

    @Test
    fun parseLrc_parsesTimestampsAndTextCorrectly() {
        val sample = """
            [00:12.50] Langit malam menyimpan cerita
            [01:05.120] Melodi mengalun pelan
            [02:00] Sampai pagi menjelang
        """.trimIndent()

        val lines = LyricsRepository.parseLrc(sample)
        assertEquals(3, lines.size)
        assertEquals(12_500L, lines[0].timeMs)
        assertEquals("Langit malam menyimpan cerita", lines[0].text)
        assertEquals(65_120L, lines[1].timeMs)
        assertEquals("Melodi mengalun pelan", lines[1].text)
        assertEquals(120_000L, lines[2].timeMs)
        assertEquals("Sampai pagi menjelang", lines[2].text)
    }
}
