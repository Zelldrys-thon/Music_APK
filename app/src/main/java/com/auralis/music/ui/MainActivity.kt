package com.auralis.music.ui

import android.Manifest
import android.animation.ObjectAnimator
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.update.UpdateCheckResult
import com.auralis.music.databinding.ActivityMainBinding
import com.auralis.music.player.FloatingPlayerService
import com.auralis.music.player.GlobalMusicPlayer
import com.auralis.music.player.MusicPlaybackService
import com.auralis.music.ui.beranda.BerandaFragment
import com.auralis.music.ui.common.ArtworkPaletteExtractor
import com.auralis.music.ui.common.GlassGlintEffect
import com.auralis.music.ui.common.UiAnimations
import com.auralis.music.ui.player.PlayerBottomSheetDialogFragment
import com.auralis.music.ui.playlist.PlaylistFragment
import com.auralis.music.ui.poster.PosterLiveFragment
import com.auralis.music.ui.profile.ProfileFragment
import com.auralis.music.ui.search.SearchFragment
import com.auralis.music.ui.update.UpdateBottomSheetDialogFragment
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val globalPlayer: GlobalMusicPlayer by lazy {
        (application as AuralisApplication).container.globalMusicPlayer
    }

    private val berandaFragment = BerandaFragment.newInstance()
    private val searchFragment = SearchFragment.newInstance()
    private val playlistFragment = PlaylistFragment.newInstance()
    private val profileFragment = ProfileFragment.newInstance()

    private var lastMiniTrackId: String? = null
    private var lastProgress: Int = 0
    private var launchOverlayAfterPermission: Boolean = false
    private var isOverlayDialogShowing: Boolean = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (FloatingPlayerService.canDrawOverlay(this)) {
            Toast.makeText(
                this,
                "Floating Player aktif — otomatis muncul saat keluar aplikasi",
                Toast.LENGTH_SHORT
            ).show()
            if (launchOverlayAfterPermission) {
                launchOverlayAfterPermission = false
                FloatingPlayerService.wasManuallyClosed = false
                FloatingPlayerService.start(this)
            }
        } else {
            launchOverlayAfterPermission = false
            Toast.makeText(this, "Izin overlay belum diberikan", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupNavigation(savedInstanceState)
        setupGlobalMiniPlayer()
        observeGlobalPlayerState()
        requestNotificationPermissionIfNeeded()
        checkForUpdatesSilentlyOnStartup()
        observeAppThemeAndVip()
        GlassGlintEffect.attach(binding.mainRoot, this)
    }

    private fun observeAppThemeAndVip() {
        val container = (application as com.auralis.music.AuralisApplication).container
        lifecycleScope.launch {
            container.vipManager.refreshConfigAndStatus()
        }
        lifecycleScope.launch {
            container.appThemeManager.selectedThemeId.collect {
                container.appThemeManager.applyToBackgroundView(binding.ambientGradientBg)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        FloatingPlayerService.wasManuallyClosed = false
        FloatingPlayerService.stop(this)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        maybeStartFloatingPlayerOnExit()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            maybeStartFloatingPlayerOnExit()
        }
    }

    private fun setupNavigation(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, berandaFragment)
                .commit()
        }

        supportFragmentManager.addOnBackStackChangedListener {
            val current = supportFragmentManager.findFragmentById(R.id.fragment_container)
            val hideBottomNav = current is PosterLiveFragment ||
                current is com.auralis.music.ui.vip.VipUpgradeFragment ||
                current is com.auralis.music.ui.vip.VipAdminFragment
            binding.bottomNavigation.visibility = if (hideBottomNav) View.GONE else View.VISIBLE
        }

        binding.bottomNavigation.setOnItemSelectedListener { menuItem ->
            // Pop any detail backstack (e.g. PlaylistDetailFragment) when switching top-level tabs
            if (supportFragmentManager.backStackEntryCount > 0) {
                supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
            }

            val targetFragment: Fragment = when (menuItem.itemId) {
                R.id.nav_beranda -> berandaFragment
                R.id.nav_search -> searchFragment
                R.id.nav_playlist -> playlistFragment
                R.id.nav_profile -> profileFragment
                else -> berandaFragment
            }

            supportFragmentManager.beginTransaction()
                .setCustomAnimations(
                    R.anim.fragment_enter,
                    R.anim.fragment_exit,
                    R.anim.fragment_enter,
                    R.anim.fragment_exit
                )
                .replace(R.id.fragment_container, targetFragment)
                .commit()
            true
        }
    }

    fun openSearchWithQuery(query: String) {
        binding.bottomNavigation.selectedItemId = R.id.nav_search
        if (query.isNotBlank()) {
            binding.root.post {
                searchFragment.applyExternalQuery(query)
            }
        }
    }

    fun openPlaylistTab() {
        binding.bottomNavigation.selectedItemId = R.id.nav_playlist
    }

    fun openPosterLive() {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(
                R.anim.fragment_enter,
                R.anim.fragment_exit,
                R.anim.fragment_enter,
                R.anim.fragment_exit
            )
            .replace(R.id.fragment_container, PosterLiveFragment.newInstance())
            .addToBackStack("poster_live")
            .commit()
    }

    fun openVipUpgrade() {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(
                R.anim.fragment_enter,
                R.anim.fragment_exit,
                R.anim.fragment_enter,
                R.anim.fragment_exit
            )
            .replace(R.id.fragment_container, com.auralis.music.ui.vip.VipUpgradeFragment.newInstance())
            .addToBackStack("vip_upgrade")
            .commit()
    }

    fun openVipAdmin() {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(
                R.anim.fragment_enter,
                R.anim.fragment_exit,
                R.anim.fragment_enter,
                R.anim.fragment_exit
            )
            .replace(R.id.fragment_container, com.auralis.music.ui.vip.VipAdminFragment.newInstance())
            .addToBackStack("vip_admin")
            .commit()
    }

    fun openNowPlayingPlayer() {
        if (supportFragmentManager.findFragmentByTag("player_sheet") == null) {
            PlayerBottomSheetDialogFragment.newInstance().show(
                supportFragmentManager,
                "player_sheet"
            )
        }
    }

    fun animateMiniPlayerReveal() {
        val mini = binding.layoutMiniPlayer
        if (mini.visibility != View.VISIBLE) return
        mini.animate().cancel()
        mini.alpha = 0.72f
        mini.scaleX = 0.94f
        mini.scaleY = 0.94f
        mini.translationY = -12f
        mini.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(220L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun setupGlobalMiniPlayer() {
        UiAnimations.applyPressFeedback(binding.layoutMiniPlayer, 0.98f)

        binding.layoutMiniPlayer.setOnClickListener {
            openNowPlayingPlayer()
        }

        binding.btnMiniPlayPause.setOnClickListener {
            globalPlayer.togglePlayPause()
        }

        binding.btnMiniSkipNext.setOnClickListener {
            globalPlayer.skipToNext()
        }

        binding.btnMiniClose.setOnClickListener {
            globalPlayer.clearPlayback()
        }
    }

    private fun showOverlayPermissionDialog() {
        if (isOverlayDialogShowing || isFinishing) return
        isOverlayDialogShowing = true
        AlertDialog.Builder(this, R.style.Theme_Auralis_AlertDialog)
            .setTitle("Aktifkan Floating Player")
            .setMessage("Izinkan Zellora tampil di atas aplikasi lain agar pemutar musik tetap muncul saat kamu keluar aplikasi.")
            .setPositiveButton("Izinkan Sekarang") { _, _ ->
                overlayPermissionLauncher.launch(
                    FloatingPlayerService.createOverlayPermissionIntent(this)
                )
            }
            .setNegativeButton("Nanti", null)
            .setOnDismissListener {
                isOverlayDialogShowing = false
            }
            .show()
    }

    private fun maybeStartFloatingPlayerOnExit() {
        val track = globalPlayer.playerState.value.currentTrack ?: return
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val autoFloating = prefs.getBoolean(PREF_AUTO_FLOATING_PLAYER, true)
        if (!autoFloating || FloatingPlayerService.wasManuallyClosed || FloatingPlayerService.isShowing) {
            return
        }
        if (FloatingPlayerService.canDrawOverlay(this)) {
            MusicPlaybackService.ensureRunning(this)
            FloatingPlayerService.start(this)
        }
    }

    private fun promptOverlayPermissionOnceIfNeeded() {
        if (FloatingPlayerService.canDrawOverlay(this)) return
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        if (!prefs.getBoolean(PREF_AUTO_FLOATING_PLAYER, true)) return
        if (prefs.getBoolean(PREF_ASKED_OVERLAY, false)) return

        prefs.edit().putBoolean(PREF_ASKED_OVERLAY, true).apply()
        launchOverlayAfterPermission = false
        showOverlayPermissionDialog()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        if (prefs.getBoolean(PREF_ASKED_NOTIF, false)) return
        prefs.edit().putBoolean(PREF_ASKED_NOTIF, true).apply()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun checkForUpdatesSilentlyOnStartup() {
        if (hasCheckedAutoUpdateThisSession) return
        hasCheckedAutoUpdateThisSession = true
        val updateManager = (application as AuralisApplication).container.updateManager
        lifecycleScope.launch {
            val result = updateManager.checkForUpdates()
            if (result is UpdateCheckResult.UpdateAvailable && !isFinishing && !isDestroyed) {
                if (supportFragmentManager.findFragmentByTag("update_dialog") == null) {
                    UpdateBottomSheetDialogFragment.newInstance().show(
                        supportFragmentManager,
                        "update_dialog"
                    )
                }
            }
        }
    }

    private fun observeGlobalPlayerState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                globalPlayer.playerState.collect { state ->
                    val currentTrack = state.currentTrack
                    if (currentTrack != null) {
                        if (binding.layoutMiniPlayer.visibility != View.VISIBLE) {
                            binding.layoutMiniPlayer.visibility = View.VISIBLE
                            UiAnimations.fadeSlideIn(binding.layoutMiniPlayer, translationYDp = 18f)
                        }

                        binding.tvMiniTrackTitle.text = currentTrack.displayTitle
                        binding.tvMiniTrackArtist.text = currentTrack.artistName
                        promptOverlayPermissionOnceIfNeeded()

                        if (lastMiniTrackId != currentTrack.id) {
                            lastMiniTrackId = currentTrack.id
                            binding.miniPlayerThumbnail.load(currentTrack.coverImageUrl) {
                                crossfade(true)
                                placeholder(R.drawable.ic_music_note)
                                error(R.drawable.ic_music_note)
                            }
                            UiAnimations.animateArtworkChange(binding.cardMiniThumb)
                            launch {
                                val palette = ArtworkPaletteExtractor.extract(
                                    this@MainActivity,
                                    currentTrack.coverImageUrl
                                )
                                binding.miniPlayerProgress.progressTintList =
                                    ColorStateList.valueOf(palette.accentColor)
                                androidx.core.view.ViewCompat.setBackgroundTintList(
                                    binding.btnMiniPlayPause,
                                    ColorStateList.valueOf(palette.accentColor)
                                )
                                binding.btnMiniPlayPause.imageTintList =
                                    ColorStateList.valueOf(palette.onAccentColor)
                            }
                        }

                        val playPauseIcon = if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        binding.btnMiniPlayPause.setImageResource(playPauseIcon)

                        val targetProgress = (state.progressFraction * 100).toInt()
                        if (kotlin.math.abs(targetProgress - lastProgress) > 1) {
                            ObjectAnimator.ofInt(binding.miniPlayerProgress, "progress", lastProgress, targetProgress).apply {
                                duration = 350
                                interpolator = DecelerateInterpolator()
                                start()
                            }
                            lastProgress = targetProgress
                        } else {
                            binding.miniPlayerProgress.progress = targetProgress
                            lastProgress = targetProgress
                        }
                    } else {
                        binding.layoutMiniPlayer.visibility = View.GONE
                    }
                }
            }
        }
    }

    companion object {
        const val PREFS_NAME = "auralis_settings_prefs"
        const val PREF_AUTO_FLOATING_PLAYER = "auto_floating_player"
        private const val PREF_ASKED_OVERLAY = "asked_overlay_permission"
        private const val PREF_ASKED_NOTIF = "asked_notification_permission"
        private var hasCheckedAutoUpdateThisSession: Boolean = false
    }
}
