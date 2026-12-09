package com.auralis.music.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight animated ambient gradient background with slowly drifting liquid color blobs,
 * driven by SystemClock.uptimeMillis() + postInvalidateOnAnimation() so it flows naturally
 * regardless of system Animator Duration Scale.
 */
class AmbientGradientView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var baseColor = Color.parseColor("#080714")
    private var blobColor1 = Color.parseColor("#703A249E")
    private var blobColor2 = Color.parseColor("#666E2E52")
    private var blobColor3 = Color.parseColor("#60183D6E")
    private val blobPaint1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint2 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint3 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cycleMs = 20_000L
    private var isAnimating = false

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun setThemePalette(base: Int, blob1: Int, blob2: Int, blob3: Int) {
        baseColor = base
        blobColor1 = blob1
        blobColor2 = blob2
        blobColor3 = blob3
        if (width > 0 && height > 0) {
            rebuildShaders(width, height)
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            rebuildShaders(w, h)
        }
    }

    private fun rebuildShaders(w: Int, h: Int) {
        val r1 = maxOf(w, h) * 0.65f
        val r2 = maxOf(w, h) * 0.58f
        val r3 = maxOf(w, h) * 0.62f

        blobPaint1.shader = RadialGradient(
            0f, 0f, r1,
            intArrayOf(blobColor1, blobColor1 and 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        blobPaint2.shader = RadialGradient(
            0f, 0f, r2,
            intArrayOf(blobColor2, blobColor2 and 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        blobPaint3.shader = RadialGradient(
            0f, 0f, r3,
            intArrayOf(blobColor3, blobColor3 and 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val phase = ((SystemClock.uptimeMillis() % cycleMs).toDouble() / cycleMs.toDouble()) * (2.0 * PI)
        canvas.drawColor(baseColor)

        val x1 = w * (0.28f + 0.14f * sin(phase).toFloat())
        val y1 = h * (0.22f + 0.08f * cos(phase * 0.8).toFloat())
        drawBlob(canvas, x1, y1, maxOf(w, h) * 0.65f, blobPaint1)

        val x2 = w * (0.76f + 0.13f * cos(phase + 1.4).toFloat())
        val y2 = h * (0.34f + 0.11f * sin(phase + 0.7).toFloat())
        drawBlob(canvas, x2, y2, maxOf(w, h) * 0.58f, blobPaint2)

        val x3 = w * (0.48f + 0.16f * sin(phase * 0.7 + 2.5).toFloat())
        val y3 = h * (0.78f + 0.10f * cos(phase + 1.9).toFloat())
        drawBlob(canvas, x3, y3, maxOf(w, h) * 0.62f, blobPaint3)

        if (isAnimating && visibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawBlob(canvas: Canvas, cx: Float, cy: Float, radius: Float, paint: Paint) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.drawCircle(0f, 0f, radius, paint)
        canvas.restore()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isAnimating = visibility == VISIBLE
        if (isAnimating) postInvalidateOnAnimation()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        isAnimating = visibility == VISIBLE && isAttachedToWindow
        if (isAnimating) postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        isAnimating = false
        super.onDetachedFromWindow()
    }
}
