package com.auralis.music

import android.app.Application
import com.auralis.music.data.source.remote.dummy.DummyMusicDataSource
import com.auralis.music.di.AuralisContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AuralisApplication : Application() {

    lateinit var container: AuralisContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AuralisContainer(this)
        seedStarterPlaylistsIfEmpty()
    }

    private fun seedStarterPlaylistsIfEmpty() {
        appScope.launch {
            val existing = container.playlistRepository.getAllPlaylists().first()
            if (existing.isEmpty()) {
                val p1 = container.playlistRepository.createPlaylist(
                    title = "Auralis Chillout",
                    description = "Koleksi melodi santai untuk fokus dan relaksasi.",
                    coverImageUrl = "https://images.unsplash.com/photo-1518609878373-06d740f60d8b?w=600&auto=format&fit=crop&q=80"
                )
                DummyMusicDataSource.getTrackById("aur_101")?.let {
                    container.playlistRepository.addTrackToPlaylist(p1, it)
                }
                DummyMusicDataSource.getTrackById("aur_103")?.let {
                    container.playlistRepository.addTrackToPlaylist(p1, it)
                }

                val p2 = container.playlistRepository.createPlaylist(
                    title = "Cyber Neon Energy",
                    description = "Irama synthwave dan elektronik berenergi tinggi.",
                    coverImageUrl = "https://images.unsplash.com/photo-1508700115892-45ecd05ae2ad?w=600&auto=format&fit=crop&q=80"
                )
                DummyMusicDataSource.getTrackById("aur_104")?.let {
                    container.playlistRepository.addTrackToPlaylist(p2, it)
                }
                DummyMusicDataSource.getTrackById("aur_102")?.let {
                    container.playlistRepository.addTrackToPlaylist(p2, it)
                }
                DummyMusicDataSource.getTrackById("aur_109")?.let {
                    container.playlistRepository.addTrackToPlaylist(p2, it)
                }
            }
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        container.globalMusicPlayer.release()
    }
}
