package com.auralis.music.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.IBinder
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps GlobalMusicPlayer alive in the background
 * when the user switches to other apps, with media notification controls.
 */
class MusicPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stateObserverJob: Job? = null
    private var artLoaderJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var cachedArtTrackId: String? = null
    private var cachedArtBitmap: Bitmap? = null
    private val defaultArtBitmap: Bitmap? by lazy {
        BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
    }

    private val globalPlayer: GlobalMusicPlayer by lazy {
        (application as AuralisApplication).container.globalMusicPlayer
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initMediaSession()
        observePlayerState()
    }

    private fun initMediaSession() {
        val basePlayer = globalPlayer.getMediaSessionPlayer() ?: return
        val sessionPlayer = object : ForwardingPlayer(basePlayer) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_PLAY_PAUSE -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun seekToNext() {
                globalPlayer.skipToNext()
            }

            override fun seekToNextMediaItem() {
                globalPlayer.skipToNext()
            }

            override fun seekToPrevious() {
                globalPlayer.skipToPrevious()
            }

            override fun seekToPreviousMediaItem() {
                globalPlayer.skipToPrevious()
            }
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setId("zellora_media_session")
            .setSessionActivity(openAppIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> globalPlayer.togglePlayPause()
            ACTION_NEXT -> globalPlayer.skipToNext()
            ACTION_PREVIOUS -> globalPlayer.skipToPrevious()
            ACTION_STOP -> {
                globalPlayer.pause()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val state = globalPlayer.playerState.value
        startForegroundWithNotification(state)
        return START_STICKY
    }

    private fun observePlayerState() {
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            globalPlayer.playerState.collect { state ->
                val track = state.currentTrack
                if (track != null) {
                    if (cachedArtTrackId != track.id) {
                        cachedArtTrackId = track.id
                        cachedArtBitmap = null
                        loadArtworkBitmap(track.id, track.coverImageUrl)
                    }
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(NOTIFICATION_ID, buildNotification(state))
                }
            }
        }
    }

    private fun loadArtworkBitmap(trackId: String, coverUrl: String) {
        if (coverUrl.isBlank()) return
        artLoaderJob?.cancel()
        artLoaderJob = serviceScope.launch {
            try {
                val request = ImageRequest.Builder(this@MusicPlaybackService)
                    .data(coverUrl)
                    .size(256)
                    .allowHardware(false)
                    .build()
                val result = ImageLoader(this@MusicPlaybackService).execute(request)
                if (result is SuccessResult && cachedArtTrackId == trackId) {
                    val bmp = (result.drawable as? BitmapDrawable)?.bitmap
                    if (bmp != null) {
                        cachedArtBitmap = bmp
                        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        manager.notify(NOTIFICATION_ID, buildNotification(globalPlayer.playerState.value))
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun startForegroundWithNotification(state: PlayerState) {
        val notification = buildNotification(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildNotification(state: PlayerState): Notification {
        val track = state.currentTrack
        val title = track?.displayTitle ?: "Zellora"
        val artist = track?.artistName ?: "Siap memutar musik"

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = createActionIntent(ACTION_PREVIOUS, 1)
        val playPauseIntent = createActionIntent(ACTION_PLAY_PAUSE, 2)
        val nextIntent = createActionIntent(ACTION_NEXT, 3)

        val playPauseIcon = if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        val playPauseLabel = if (state.isPlaying) "Pause" else "Play"

        val largeIcon = if (track != null && cachedArtTrackId == track.id) {
            cachedArtBitmap ?: defaultArtBitmap
        } else {
            defaultArtBitmap
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setLargeIcon(largeIcon)
            .setColor(ContextCompat.getColor(this, R.color.brand_primary))
            .setColorized(true)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText("Zellora")
            .setContentIntent(openAppIntent)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_skip_previous, "Previous", prevIntent)
            .addAction(playPauseIcon, playPauseLabel, playPauseIntent)
            .addAction(R.drawable.ic_skip_next, "Next", nextIntent)

        mediaSession?.let { session ->
            builder.setStyle(
                MediaStyleNotificationHelper.MediaStyle(session)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        }

        return builder.build()
    }

    private fun createActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MusicPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pemutaran Musik Zellora",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Kontrol pemutaran musik di latar belakang"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        mediaSession?.release()
        mediaSession = null
        artLoaderJob?.cancel()
        stateObserverJob?.cancel()
        serviceScope.cancel()
    }

    companion object {
        private const val CHANNEL_ID = "auralis_playback_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_PLAY_PAUSE = "com.auralis.music.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.auralis.music.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.auralis.music.ACTION_PREVIOUS"
        const val ACTION_STOP = "com.auralis.music.ACTION_STOP"

        fun ensureRunning(context: Context) {
            val intent = Intent(context, MusicPlaybackService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, MusicPlaybackService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
