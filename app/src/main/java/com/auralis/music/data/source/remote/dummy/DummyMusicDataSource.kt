package com.auralis.music.data.source.remote.dummy

import com.auralis.music.core.model.Track

/**
 * Provides offline mock music data adhering to Spotify-style music discovery.
 * Uses verified open audio streaming links for testing playback mechanics.
 */
object DummyMusicDataSource {

    private val sampleTracks = listOf(
        Track(
            id = "aur_101",
            title = "Midnight Horizon",
            artistName = "Auralis Dreamer",
            albumTitle = "Neon Echoes",
            durationSeconds = 214,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/05/27/audio_1808fbf07a.mp3?filename=lofi-study-112191.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1518609878373-06d740f60d8b?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-03-15",
            genre = "Lo-Fi Chill",
            playCount = 1428000
        ),
        Track(
            id = "aur_102",
            title = "Solar Flare",
            artistName = "HyperNova",
            albumTitle = "Cosmic Odyssey",
            durationSeconds = 188,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/01/18/audio_d0a13f69d2.mp3?filename=electronic-future-beats-117997.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-04-10",
            genre = "Electronic",
            playCount = 3890120
        ),
        Track(
            id = "aur_103",
            title = "Velvet Rain",
            artistName = "Luna Eclipse",
            albumTitle = "Quiet Thoughts",
            durationSeconds = 245,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/11/06/audio_03d6d5ef67.mp3?filename=chill-abstract-intention-12099.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-01-20",
            genre = "Acoustic Pop",
            playCount = 890450
        ),
        Track(
            id = "aur_104",
            title = "Cyber City Neon",
            artistName = "RetroGrid",
            albumTitle = "Future Nostalgia 1984",
            durationSeconds = 195,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/03/15/audio_c8c8a73467.mp3?filename=synthwave-80s-110045.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1508700115892-45ecd05ae2ad?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-05-01",
            genre = "Synthwave",
            playCount = 5230900
        ),
        Track(
            id = "aur_105",
            title = "Echoes of Eternity",
            artistName = "Sora & The Whispers",
            albumTitle = "Atmospheres",
            durationSeconds = 260,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/10/14/audio_9939f77ced.mp3?filename=cinematic-time-lapse-115672.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-02-18",
            genre = "Cinematic Ambient",
            playCount = 741200
        ),
        Track(
            id = "aur_106",
            title = "Summer Breeze Groove",
            artistName = "The Coastline",
            albumTitle = "Endless Sunset",
            durationSeconds = 175,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/02/07/audio_d0c6ff1bab.mp3?filename=summer-tropical-house-11359.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1493225457124-a3eb161ffa5f?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-06-11",
            genre = "Tropical Pop",
            playCount = 2105400
        ),
        Track(
            id = "aur_107",
            title = "Shadows in the Mist",
            artistName = "Dark Aura",
            albumTitle = "Midnight Chronicles",
            durationSeconds = 230,
            audioUrl = "https://cdn.pixabay.com/download/audio/2021/09/06/audio_731427c3bc.mp3?filename=deep-urban-6238.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1459749411175-04bf5292ceea?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-04-29",
            genre = "Dark Trap",
            playCount = 1890300
        ),
        Track(
            id = "aur_108",
            title = "Golden Hour Waltz",
            artistName = "Klara Vane",
            albumTitle = "Piano Solitude",
            durationSeconds = 162,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/03/10/audio_c8c8a73467.mp3?filename=relaxing-piano-110045.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1520523839898-507127022f46?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-03-02",
            genre = "Neoclassical",
            playCount = 612000
        ),
        Track(
            id = "aur_109",
            title = "Astral Journey",
            artistName = "Nebula Groove",
            albumTitle = "Infinite Horizon",
            durationSeconds = 205,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/01/18/audio_d0a13f69d2.mp3?filename=electronic-future-beats-117997.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-06-20",
            genre = "Synthwave",
            playCount = 3120400
        ),
        Track(
            id = "aur_110",
            title = "Starlight Reverie",
            artistName = "Aurora Pulse",
            albumTitle = "Moonlit Dreams",
            durationSeconds = 228,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/05/27/audio_1808fbf07a.mp3?filename=lofi-study-112191.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1465847899084-d164df4dedc6?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-07-04",
            genre = "Lo-Fi Chill",
            playCount = 2891000
        ),
        Track(
            id = "aur_111",
            title = "Thunderstruck Drive",
            artistName = "Iron Volt",
            albumTitle = "Overdrive",
            durationSeconds = 192,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/03/15/audio_c8c8a73467.mp3?filename=synthwave-80s-110045.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-05-18",
            genre = "Rock",
            playCount = 4120300
        ),
        Track(
            id = "aur_112",
            title = "Daydream in Paris",
            artistName = "Chantal Roy",
            albumTitle = "Café Melodies",
            durationSeconds = 178,
            audioUrl = "https://cdn.pixabay.com/download/audio/2022/11/06/audio_03d6d5ef67.mp3?filename=chill-abstract-intention-12099.mp3",
            coverImageUrl = "https://images.unsplash.com/photo-1507676184212-d03ab07a01bf?w=600&auto=format&fit=crop&q=80",
            releaseDate = "2024-06-01",
            genre = "Acoustic Pop",
            playCount = 1350000
        )
    )

    fun getAllTracks(): List<Track> = sampleTracks

    fun getTrendingTracks(limit: Int = 10): List<Track> {
        return sampleTracks.sortedByDescending { it.playCount }.take(limit)
    }

    fun getDiscoveryTracks(limit: Int = 10): List<Track> {
        return sampleTracks.shuffled().take(limit)
    }

    fun getRecommendedTracks(limit: Int = 10): List<Track> {
        return sampleTracks.take(limit)
    }

    fun getTracksByGenre(genre: String): List<Track> {
        if (genre.isBlank() || genre.equals("Semua", ignoreCase = true)) {
            return sampleTracks
        }
        if (genre.equals("Trending", ignoreCase = true)) {
            return getTrendingTracks()
        }
        return sampleTracks.filter { it.genre.contains(genre, ignoreCase = true) }
    }

    fun searchTracks(query: String): List<Track> {
        if (query.isBlank()) return sampleTracks
        return sampleTracks.filter {
            it.title.contains(query, ignoreCase = true) ||
            it.artistName.contains(query, ignoreCase = true) ||
            it.genre.contains(query, ignoreCase = true)
        }
    }

    fun getTrackById(id: String): Track? {
        return sampleTracks.find { it.id == id }
    }
}
