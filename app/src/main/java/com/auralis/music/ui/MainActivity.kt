package com.auralis.music.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.databinding.ActivityMainBinding
import com.auralis.music.player.GlobalMusicPlayer
import com.auralis.music.ui.beranda.BerandaFragment
import com.auralis.music.ui.player.PlayerBottomSheetDialogFragment
import com.auralis.music.ui.playlist.PlaylistFragment
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val globalPlayer: GlobalMusicPlayer by lazy {
        (application as AuralisApplication).container.globalMusicPlayer
    }

    private val berandaFragment = BerandaFragment.newInstance()
    private val playlistFragment = PlaylistFragment.newInstance()
    private val profileFragment = com.auralis.music.ui.profile.ProfileFragment.newInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupNavigation(savedInstanceState)
        setupGlobalMiniPlayer()
        observeGlobalPlayerState()
    }

    private fun setupNavigation(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, berandaFragment)
                .commit()
        }

        binding.bottomNavigation.setOnItemSelectedListener { menuItem ->
            val targetFragment: Fragment = when (menuItem.itemId) {
                R.id.nav_beranda -> berandaFragment
                R.id.nav_playlist -> playlistFragment
                R.id.nav_profile -> profileFragment
                else -> berandaFragment
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, targetFragment)
                .commit()
            true
        }
    }

    private fun setupGlobalMiniPlayer() {
        binding.layoutMiniPlayer.setOnClickListener {
            PlayerBottomSheetDialogFragment.newInstance().show(
                supportFragmentManager,
                "player_sheet"
            )
        }

        binding.btnMiniPlayPause.setOnClickListener {
            globalPlayer.togglePlayPause()
        }

        binding.btnMiniSkipNext.setOnClickListener {
            globalPlayer.skipToNext()
        }
    }

    private fun observeGlobalPlayerState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                globalPlayer.playerState.collect { state ->
                    val currentTrack = state.currentTrack
                    if (currentTrack != null) {
                        binding.layoutMiniPlayer.visibility = View.VISIBLE
                        binding.tvMiniTrackTitle.text = currentTrack.title
                        binding.tvMiniTrackArtist.text = currentTrack.artistName

                        binding.miniPlayerThumbnail.load(currentTrack.coverImageUrl) {
                            crossfade(true)
                            placeholder(R.drawable.ic_music_note)
                            error(R.drawable.ic_music_note)
                        }

                        val playPauseIcon = if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        binding.btnMiniPlayPause.setImageResource(playPauseIcon)

                        val progress = (state.progressFraction * 100).toInt()
                        binding.miniPlayerProgress.progress = progress
                    } else {
                        binding.layoutMiniPlayer.visibility = View.GONE
                    }
                }
            }
        }
    }
}
