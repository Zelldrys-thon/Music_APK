package com.auralis.music.player

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * System-level floating music player overlay (WindowManager TYPE_APPLICATION_OVERLAY).
 * Supports dragging, minimizing into a compact bubble, expanding into a glass mini-player,
 * and controlling GlobalMusicPlayer across apps.
 */
class FloatingPlayerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var observerJob: Job? = null

    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private lateinit var layoutParams: WindowManager.LayoutParams

    private var isMinimizedBubble = false
    private var lastLoadedTrackId: String? = null

    private val globalPlayer: GlobalMusicPlayer by lazy {
        (application as AuralisApplication).container.globalMusicPlayer
    }

    override fun onCreate() {
        super.onCreate()
        if (!canDrawOverlay(this)) {
            stopSelf()
            return
        }
        isShowing = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupOverlayWindow()
        observePlayerState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE) {
            wasManuallyClosed = true
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun setupOverlayWindow() {
        val themedContext = ContextThemeWrapper(this, R.style.Theme_Auralis)
        val inflater = LayoutInflater.from(themedContext)
        val root = inflater.inflate(R.layout.layout_floating_overlay, null)
        overlayView = root

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val metrics = resources.displayMetrics
        val maxX = (metrics.widthPixels - 160).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - 160).coerceAtLeast(0)

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX.coerceIn(0, maxX)
            y = savedY.coerceIn(60, maxY)
        }

        val bubbleView = root.findViewById<View>(R.id.layout_floating_bubble)
        val miniView = root.findViewById<View>(R.id.layout_floating_mini)
        val headerRow = root.findViewById<View>(R.id.layout_floating_header)
        val progressRow = root.findViewById<View>(R.id.pb_floating_progress)
        val controlsRow = root.findViewById<View>(R.id.layout_floating_controls_row)
        val buttonsRow = root.findViewById<View>(R.id.layout_floating_buttons)
        val btnResizeDot = root.findViewById<View>(R.id.btn_floating_resize_dot)

        val btnMinimize = root.findViewById<ImageButton>(R.id.btn_floating_minimize)
        val btnClose = root.findViewById<ImageButton>(R.id.btn_floating_close)
        val btnPrev = root.findViewById<ImageButton>(R.id.btn_floating_prev)
        val btnPlayPause = root.findViewById<ImageButton>(R.id.btn_floating_play_pause)
        val btnNext = root.findViewById<ImageButton>(R.id.btn_floating_next)
        val infoArea = root.findViewById<View>(R.id.layout_floating_info)
        val coverCard = root.findViewById<View>(R.id.card_floating_cover)
        val tvTitle = root.findViewById<TextView>(R.id.tv_floating_title)
        val tvArtist = root.findViewById<TextView>(R.id.tv_floating_artist)

        btnMinimize.setOnClickListener {
            toggleBubbleMode(true, bubbleView, miniView)
        }

        btnClose.setOnClickListener {
            wasManuallyClosed = true
            stopSelf()
        }

        btnPrev.setOnClickListener { globalPlayer.skipToPrevious() }
        btnPlayPause.setOnClickListener { globalPlayer.togglePlayPause() }
        btnNext.setOnClickListener { globalPlayer.skipToNext() }

        val openAppClick = View.OnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            stopSelf()
        }
        infoArea.setOnClickListener(openAppClick)
        coverCard.setOnClickListener(openAppClick)

        attachDragListener(bubbleView) {
            toggleBubbleMode(false, bubbleView, miniView)
        }
        attachDragListener(miniView)
        attachResizeListener(
            handle = btnResizeDot,
            miniView = miniView,
            headerRow = headerRow,
            progressRow = progressRow,
            controlsRow = controlsRow,
            buttonsRow = buttonsRow,
            coverCard = coverCard,
            btnPrev = btnPrev,
            btnPlayPause = btnPlayPause,
            btnNext = btnNext,
            tvTitle = tvTitle,
            tvArtist = tvArtist
        )

        if (savedScale != 1f) {
            applyFloatingSize(
                miniView = miniView,
                headerRow = headerRow,
                progressRow = progressRow,
                controlsRow = controlsRow,
                buttonsRow = buttonsRow,
                coverCard = coverCard,
                btnPrev = btnPrev,
                btnPlayPause = btnPlayPause,
                btnNext = btnNext,
                tvTitle = tvTitle,
                tvArtist = tvArtist,
                scale = savedScale
            )
        }

        try {
            windowManager.addView(root, layoutParams)
        } catch (_: Exception) {
            isShowing = false
            stopSelf()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachResizeListener(
        handle: View,
        miniView: View,
        headerRow: View,
        progressRow: View,
        controlsRow: View,
        buttonsRow: View,
        coverCard: View,
        btnPrev: View,
        btnPlayPause: View,
        btnNext: View,
        tvTitle: TextView,
        tvArtist: TextView
    ) {
        var startRawX = 0f
        var startRawY = 0f
        var startScale = 1f
        var dragged = false

        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startScale = savedScale
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val dy = event.rawY - startRawY
                    if (abs(dx) > 6f || abs(dy) > 6f) {
                        dragged = true
                    }
                    val baseWidthPx = 284f * resources.displayMetrics.density
                    val deltaRatio = ((dx + dy) * 0.5f) / baseWidthPx
                    val newScale = (startScale + deltaRatio).coerceIn(0.74f, 1.25f)
                    savedScale = newScale
                    applyFloatingSize(
                        miniView, headerRow, progressRow, controlsRow, buttonsRow,
                        coverCard, btnPrev, btnPlayPause, btnNext, tvTitle, tvArtist, newScale
                    )
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        val nextScale = when {
                            savedScale < 0.88f -> 1.0f
                            savedScale < 1.12f -> 1.18f
                            else -> 0.78f
                        }
                        savedScale = nextScale
                        applyFloatingSize(
                            miniView, headerRow, progressRow, controlsRow, buttonsRow,
                            coverCard, btnPrev, btnPlayPause, btnNext, tvTitle, tvArtist, nextScale
                        )
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun applyFloatingSize(
        miniView: View,
        headerRow: View,
        progressRow: View,
        controlsRow: View,
        buttonsRow: View,
        coverCard: View,
        btnPrev: View,
        btnPlayPause: View,
        btnNext: View,
        tvTitle: TextView,
        tvArtist: TextView,
        scale: Float
    ) {
        val d = resources.displayMetrics.density
        val isSimpleMode = scale < 0.88f

        headerRow.visibility = if (isSimpleMode) View.GONE else View.VISIBLE
        progressRow.visibility = if (isSimpleMode) View.GONE else View.VISIBLE

        val controlsLp = controlsRow.layoutParams as ViewGroup.MarginLayoutParams
        controlsLp.topMargin = if (isSimpleMode) 0 else (8f * d).toInt()
        controlsRow.layoutParams = controlsLp

        buttonsRow.setPadding(
            if (isSimpleMode) (6f * d).toInt() else 0,
            0,
            if (isSimpleMode) (24f * d).toInt() else (18f * d).toInt(),
            0
        )

        if (isSimpleMode) {
            miniView.layoutParams = miniView.layoutParams.apply {
                width = WindowManager.LayoutParams.WRAP_CONTENT
                height = WindowManager.LayoutParams.WRAP_CONTENT
            }
            miniView.setPadding((10f * d).toInt(), (8f * d).toInt(), (10f * d).toInt(), (8f * d).toInt())
        } else {
            miniView.layoutParams = miniView.layoutParams.apply {
                width = (284f * scale * d).toInt()
                height = WindowManager.LayoutParams.WRAP_CONTENT
            }
            miniView.setPadding((12f * d).toInt(), (10f * d).toInt(), (12f * d).toInt(), (8f * d).toInt())
        }

        val coverPx = (42f * (0.85f + 0.15f * scale) * d).toInt()
        coverCard.layoutParams = coverCard.layoutParams.apply {
            width = coverPx
            height = coverPx
        }

        val sideBtnPx = if (isSimpleMode) (36f * d).toInt() else (34f * (0.85f + 0.15f * scale) * d).toInt()
        btnPrev.layoutParams = btnPrev.layoutParams.apply {
            width = sideBtnPx
            height = sideBtnPx
        }
        btnNext.layoutParams = btnNext.layoutParams.apply {
            width = sideBtnPx
            height = sideBtnPx
        }

        val mainBtnPx = if (isSimpleMode) (40f * d).toInt() else (38f * (0.85f + 0.15f * scale) * d).toInt()
        btnPlayPause.layoutParams = btnPlayPause.layoutParams.apply {
            width = mainBtnPx
            height = mainBtnPx
        }

        tvTitle.textSize = (13f * (0.88f + 0.12f * scale)).coerceIn(11f, 15f)
        tvArtist.textSize = (11f * (0.88f + 0.12f * scale)).coerceIn(9.5f, 13f)
        miniView.requestLayout()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(target: View, onTap: (() -> Unit)? = null) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        target.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) {
                        isDragging = true
                    }
                    layoutParams.x = initialX + dx
                    layoutParams.y = initialY + dy
                    savedX = layoutParams.x
                    savedY = layoutParams.y
                    overlayView?.let {
                        if (it.isAttachedToWindow) {
                            try {
                                windowManager.updateViewLayout(it, layoutParams)
                            } catch (_: Exception) {
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    savedX = layoutParams.x
                    savedY = layoutParams.y
                    if (!isDragging) {
                        onTap?.invoke()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleBubbleMode(minimize: Boolean, bubbleView: View, miniView: View) {
        isMinimizedBubble = minimize
        if (minimize) {
            miniView.visibility = View.GONE
            bubbleView.visibility = View.VISIBLE
            bubbleView.scaleX = 0.8f
            bubbleView.scaleY = 0.8f
            bubbleView.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
        } else {
            bubbleView.visibility = View.GONE
            miniView.visibility = View.VISIBLE
            miniView.alpha = 0f
            miniView.scaleX = 0.92f
            miniView.scaleY = 0.92f
            miniView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
        }
    }

    private fun observePlayerState() {
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            globalPlayer.playerState.collect { state ->
                val root = overlayView ?: return@collect
                val track = state.currentTrack

                val tvTitle = root.findViewById<TextView>(R.id.tv_floating_title)
                val tvArtist = root.findViewById<TextView>(R.id.tv_floating_artist)
                val ivCover = root.findViewById<ImageView>(R.id.iv_floating_cover)
                val ivBubbleCover = root.findViewById<ImageView>(R.id.iv_bubble_cover)
                val ivBubbleStatus = root.findViewById<ImageView>(R.id.iv_bubble_status)
                val btnPlayPause = root.findViewById<ImageButton>(R.id.btn_floating_play_pause)
                val progressBar = root.findViewById<ProgressBar>(R.id.pb_floating_progress)

                if (track != null) {
                    tvTitle.text = track.displayTitle
                    tvArtist.text = track.artistName
                    if (lastLoadedTrackId != track.id) {
                        lastLoadedTrackId = track.id
                        ivCover.load(track.coverImageUrl) {
                            crossfade(true)
                            placeholder(R.drawable.ic_music_note)
                            error(R.drawable.ic_music_note)
                        }
                        ivBubbleCover.load(track.coverImageUrl) {
                            crossfade(true)
                            placeholder(R.drawable.ic_music_note)
                            error(R.drawable.ic_music_note)
                        }
                    }
                } else {
                    tvTitle.text = "Zellora"
                    tvArtist.text = "Belum ada lagu diputar"
                }

                val iconRes = if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                btnPlayPause.setImageResource(iconRes)
                ivBubbleStatus.setImageResource(iconRes)
                progressBar.progress = (state.progressFraction * 100).toInt()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isShowing = false
        observerJob?.cancel()
        serviceScope.cancel()
        overlayView?.let {
            if (it.isAttachedToWindow) {
                windowManager.removeView(it)
            }
        }
        overlayView = null
    }

    companion object {
        const val ACTION_CLOSE = "com.auralis.music.FLOATING_CLOSE"

        @Volatile
        var isShowing: Boolean = false

        @Volatile
        var wasManuallyClosed: Boolean = false

        private var savedX: Int = 40
        private var savedY: Int = 220
        private var savedScale: Float = 1.0f

        fun canDrawOverlay(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }

        fun createOverlayPermissionIntent(context: Context): Intent {
            return Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        }

        fun start(context: Context) {
            if (!canDrawOverlay(context)) return
            try {
                context.startService(Intent(context, FloatingPlayerService::class.java))
            } catch (_: Exception) {
                // Ignore if OS restricts service start when backgrounded
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, FloatingPlayerService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
