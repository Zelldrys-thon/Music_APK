package com.auralis.music.ui.common

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.auralis.music.R
import com.google.android.material.button.MaterialButton
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Provides a continuous, soft, moving liquid-glass luminous rim & specular sheen
 * on glass buttons using ViewOverlay + postOnAnimation (works even at 0.0x animation scale).
 */
class GlassGlintEffect private constructor(
    private val rootView: ViewGroup
) : DefaultLifecycleObserver {

    private val attachedButtons = WeakHashMap<View, GlassGlowDrawable>()
    private val handler = Handler(Looper.getMainLooper())
    private var isStarted = false
    private val cycleMs = 3400L

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!isStarted || !rootView.isAttachedToWindow) return
            val phase = (SystemClock.uptimeMillis() % cycleMs).toFloat() / cycleMs.toFloat()
            attachedButtons.entries.forEach { (view, drawable) ->
                if (view.isAttachedToWindow && view.isShown && view.width > 0 && view.height > 0) {
                    drawable.updatePhase(phase)
                }
            }
            rootView.postOnAnimation(this)
        }
    }

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (!isStarted || !rootView.isAttachedToWindow) return
            scanAndAttach(rootView)
            handler.postDelayed(this, 1200L)
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        isStarted = true
        scanAndAttach(rootView)
        rootView.removeCallbacks(frameRunnable)
        rootView.postOnAnimation(frameRunnable)
        handler.removeCallbacks(scanRunnable)
        handler.postDelayed(scanRunnable, 600L)
    }

    override fun onStop(owner: LifecycleOwner) {
        isStarted = false
        rootView.removeCallbacks(frameRunnable)
        handler.removeCallbacks(scanRunnable)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        isStarted = false
        rootView.removeCallbacks(frameRunnable)
        handler.removeCallbacksAndMessages(null)
        attachedButtons.forEach { (view, drawable) ->
            view.overlay.remove(drawable)
        }
        attachedButtons.clear()
    }

    private fun scanAndAttach(group: ViewGroup) {
        val maxBtnPx = (group.resources.displayMetrics.density * 280).toInt()
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child.width > 0 && child.height > 0 && isGlassButton(child, maxBtnPx)) {
                ensureAttached(child)
            }
            if (child is ViewGroup) {
                scanAndAttach(child)
            }
        }
    }

    private fun isGlassButton(view: View, maxBtnPx: Int): Boolean {
        if (!view.isClickable) return false
        if (view.width > maxBtnPx || view.height > maxBtnPx) return false
        if (view is ImageButton || view is MaterialButton) return true
        if (view is TextView && view.background != null) return true
        val id = view.id
        return id == R.id.btn_mini_play_pause ||
            id == R.id.btn_hero_play ||
            id == R.id.iv_header_search ||
            id == R.id.btn_track_play_pill ||
            id == R.id.btn_player_play_pause ||
            id == R.id.btn_player_vinyl ||
            id == R.id.btn_player_lyrics
    }

    private fun ensureAttached(target: View) {
        if (attachedButtons.containsKey(target)) return
        if (target.getTag(R.id.tag_glass_glow_attached) == true) return

        val phaseOffset = (abs(System.identityHashCode(target)) % 100) / 100f
        val drawable = GlassGlowDrawable(target, phaseOffset)
        drawable.setBounds(0, 0, target.width, target.height)
        target.overlay.add(drawable)
        target.setTag(R.id.tag_glass_glow_attached, true)

        target.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val w = right - left
            val h = bottom - top
            if (w > 0 && h > 0) {
                drawable.setBounds(0, 0, w, h)
                drawable.onResize(w, h)
            }
        }
        attachedButtons[target] = drawable
    }

    private class GlassGlowDrawable(
        host: View,
        private val phaseOffset: Float
    ) : android.graphics.drawable.Drawable() {

        private var widthPx = host.width
        private var heightPx = host.height
        private var currentPhase = phaseOffset

        private val rect = RectF()
        private var cornerRadius = 0f
        private val density = host.resources.displayMetrics.density

        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = density * 2.0f
        }
        private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sweepMatrix = Matrix()
        private val glintMatrix = Matrix()

        private var sweepShader: SweepGradient? = null
        private var glintShader: LinearGradient? = null

        init {
            rebuildShaders(widthPx, heightPx)
        }

        fun onResize(w: Int, h: Int) {
            if (w != widthPx || h != heightPx) {
                widthPx = w
                heightPx = h
                rebuildShaders(w, h)
            }
        }

        private fun rebuildShaders(w: Int, h: Int) {
            if (w <= 0 || h <= 0) return
            val inset = rimPaint.strokeWidth * 0.55f
            rect.set(inset, inset, w - inset, h - inset)
            cornerRadius = if (abs(w - h) <= density * 6f) {
                minOf(w, h) * 0.5f
            } else {
                minOf(w, h) * 0.42f
            }

            sweepShader = SweepGradient(
                w * 0.5f,
                h * 0.5f,
                intArrayOf(
                    Color.argb(35, 255, 255, 255),
                    Color.argb(150, 255, 255, 255),
                    Color.argb(135, 210, 195, 255),
                    Color.argb(30, 255, 255, 255),
                    Color.argb(120, 255, 255, 255),
                    Color.argb(35, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.18f, 0.36f, 0.58f, 0.80f, 1f)
            )
            rimPaint.shader = sweepShader

            val bandW = maxOf(w * 0.55f, density * 28f)
            glintShader = LinearGradient(
                0f, 0f, bandW, bandW * 0.5f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(72, 255, 255, 255),
                    Color.argb(105, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.42f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
            glintPaint.shader = glintShader
        }

        fun updatePhase(globalPhase: Float) {
            currentPhase = (globalPhase + phaseOffset) % 1f
            invalidateSelf()
        }

        override fun draw(canvas: Canvas) {
            if (widthPx <= 0 || heightPx <= 0) return

            val breathe = 0.62f + 0.38f * sin(currentPhase * 2.0 * PI).toFloat()
            rimPaint.alpha = (255 * breathe).toInt().coerceIn(95, 235)
            sweepShader?.let { shader ->
                sweepMatrix.setRotate(currentPhase * 360f, widthPx * 0.5f, heightPx * 0.5f)
                shader.setLocalMatrix(sweepMatrix)
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, rimPaint)

            if (currentPhase < 0.34f) {
                val t = currentPhase / 0.34f
                val bandW = maxOf(widthPx * 0.55f, density * 28f)
                val offsetX = (widthPx + bandW * 1.4f) * t - bandW
                glintShader?.let { shader ->
                    glintMatrix.setTranslate(offsetX, 0f)
                    shader.setLocalMatrix(glintMatrix)
                    glintPaint.alpha = (sin(t * PI) * 215).toInt().coerceIn(0, 215)
                    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, glintPaint)
                }
            }
        }

        override fun setAlpha(alpha: Int) {
            rimPaint.alpha = alpha
            glintPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            rimPaint.colorFilter = colorFilter
            glintPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        fun attach(rootView: ViewGroup, lifecycleOwner: LifecycleOwner): GlassGlintEffect {
            val effect = GlassGlintEffect(rootView)
            lifecycleOwner.lifecycle.addObserver(effect)
            return effect
        }

        fun attachToView(target: View) {
            if (target.getTag(R.id.tag_glass_glow_attached) == true) return
            target.setTag(R.id.tag_glass_glow_attached, true)

            val phaseOffset = (abs(System.identityHashCode(target)) % 100) / 100f
            val drawable = GlassGlowDrawable(target, phaseOffset)
            target.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                val w = right - left
                val h = bottom - top
                if (w > 0 && h > 0) {
                    drawable.setBounds(0, 0, w, h)
                    drawable.onResize(w, h)
                }
            }
            target.post {
                if (!target.isAttachedToWindow || target.width <= 0 || target.height <= 0) return@post
                drawable.setBounds(0, 0, target.width, target.height)
                drawable.onResize(target.width, target.height)
                target.overlay.add(drawable)
            }

            val cycleMs = 3600L
            var running = false
            val frameStep = object : Runnable {
                override fun run() {
                    if (!running || !target.isAttachedToWindow) return
                    if (target.isShown) {
                        val phase = (SystemClock.uptimeMillis() % cycleMs).toFloat() / cycleMs.toFloat()
                        drawable.updatePhase(phase)
                    }
                    target.postOnAnimation(this)
                }
            }

            target.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (!running) {
                        running = true
                        target.postOnAnimation(frameStep)
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    running = false
                    target.removeCallbacks(frameStep)
                }
            })
            if (target.isAttachedToWindow) {
                running = true
                target.postOnAnimation(frameStep)
            }
        }
    }
}
