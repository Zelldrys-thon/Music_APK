package com.auralis.music.di

import android.content.Context
import com.auralis.music.BuildConfig
import com.auralis.music.data.repository.HistoryRepository
import com.auralis.music.data.repository.HistoryRepositoryImpl
import com.auralis.music.data.repository.MusicRepository
import com.auralis.music.data.repository.MusicRepositoryImpl
import com.auralis.music.data.repository.PlaylistRepository
import com.auralis.music.data.repository.PlaylistRepositoryImpl
import com.auralis.music.data.source.local.db.AuralisDatabase
import com.auralis.music.data.source.remote.api.JamendoApiService
import com.auralis.music.data.source.remote.api.MetadataApiService
import com.auralis.music.player.GlobalMusicPlayer
import com.auralis.music.player.GlobalMusicPlayerImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Service Locator & Dependency Container.
 * Configures Jamendo API, iTunes Metadata API, Room Database, and Global Player.
 */
class AuralisContainer(private val context: Context) {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Local Database
    val database: AuralisDatabase by lazy {
        AuralisDatabase.getInstance(context)
    }

    // JSON Parser
    private val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    // HTTP Cache & OkHttpClient (20MB disk cache for metadata & track lists)
    private val okHttpClient: OkHttpClient by lazy {
        val cacheDir = File(context.cacheDir, "auralis_network_cache")
        val cache = Cache(cacheDir, 20L * 1024L * 1024L)

        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS else HttpLoggingInterceptor.Level.NONE
        }

        OkHttpClient.Builder()
            .cache(cache)
            .addInterceptor(loggingInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    // Jamendo REST API Service
    val jamendoApiService: JamendoApiService by lazy {
        val contentType = "application/json".toMediaType()
        Retrofit.Builder()
            .baseUrl(BuildConfig.JAMENDO_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(JamendoApiService::class.java)
    }

    // Secondary Metadata API Service (iTunes Search)
    val metadataApiService: MetadataApiService by lazy {
        val contentType = "application/json".toMediaType()
        Retrofit.Builder()
            .baseUrl(BuildConfig.ITUNES_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(MetadataApiService::class.java)
    }

    // GitHub API Service for Auto Update
    val gitHubApiService: com.auralis.music.data.source.remote.api.GitHubApiService by lazy {
        val contentType = "application/json".toMediaType()
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(com.auralis.music.data.source.remote.api.GitHubApiService::class.java)
    }

    val updateManager: com.auralis.music.core.update.UpdateManager by lazy {
        com.auralis.music.core.update.UpdateManager(context, gitHubApiService, okHttpClient)
    }

    // Modular Music Provider (NewPipeExtractor)
    val musicProvider: com.auralis.music.data.provider.MusicProvider by lazy {
        com.auralis.music.data.provider.NewPipeMusicProvider(okHttpClient)
    }

    // Fallback Music Provider & Resolver (Scrapr Spotify)
    val spotifyScraprProvider: com.auralis.music.data.provider.SpotifyScraprProvider by lazy {
        com.auralis.music.data.provider.SpotifyScraprProvider(okHttpClient)
    }

    val offlineTrackManager: com.auralis.music.data.offline.OfflineTrackManager by lazy {
        com.auralis.music.data.offline.OfflineTrackManager(context, okHttpClient, musicProvider)
    }

    val playbackProvider: com.auralis.music.player.PlaybackProvider by lazy {
        com.auralis.music.player.DefaultPlaybackProvider(musicProvider, offlineTrackManager)
    }

    // Repositories
    val historyRepository: HistoryRepository by lazy {
        HistoryRepositoryImpl(database.historyDao(), context)
    }

    val searchHistoryStore: com.auralis.music.data.repository.SearchHistoryStore by lazy {
        com.auralis.music.data.repository.SearchHistoryStore(context)
    }

    val lyricsRepository: com.auralis.music.data.repository.LyricsRepository by lazy {
        com.auralis.music.data.repository.LyricsRepository(okHttpClient)
    }

    val playlistRepository: PlaylistRepository by lazy {
        PlaylistRepositoryImpl(database.playlistDao(), database.favoriteDao())
    }

    val musicRepository: MusicRepository by lazy {
        com.auralis.music.data.repository.ProviderMusicRepositoryImpl(
            musicProvider = musicProvider,
            favoriteDao = database.favoriteDao(),
            fallbackProvider = spotifyScraprProvider
        )
    }

    // Shared Beranda tracks snapshot for instant Poster Live card picker
    val cachedBerandaTracks = kotlinx.coroutines.flow.MutableStateFlow<List<com.auralis.music.core.model.Track>>(emptyList())

    // VIP & Payment Manager
    val vipManager: com.auralis.music.vip.VipManager by lazy {
        com.auralis.music.vip.VipManager(context, okHttpClient, json)
    }

    // App Theme Manager (VIP Custom Themes)
    val appThemeManager: com.auralis.music.ui.common.AppThemeManager by lazy {
        com.auralis.music.ui.common.AppThemeManager(context)
    }

    // Global Music Player
    val globalMusicPlayer: GlobalMusicPlayer by lazy {
        GlobalMusicPlayerImpl(
            context = context,
            playbackProvider = playbackProvider,
            onTrackStarted = { track ->
                applicationScope.launch {
                    historyRepository.recordPlayback(track)
                }
            }
        )
    }
}
