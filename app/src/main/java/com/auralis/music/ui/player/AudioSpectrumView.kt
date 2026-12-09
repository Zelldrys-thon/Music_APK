package com.auralis.music.ui.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.auralis.music.player.AudioVisualizerEngine

class AudioSpectrumView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var targetBands = FloatArray(AudioVisualizerEngine.BAND_COUNT)
    private val displayBands = FloatArray(AudioVisualizerEngine.BAND_COUNT)
    private var accentColor: Int = Color.parseColor("#8B5CF6")
    private var secondaryColor: Int = Color.parseColor("#EC4899")

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()

    fun setAccentColor(color: Int) {
        if (accentColor != color) {
            accentColor = color
            updateShader()
            invalidate()
        }
    }

    fun updateBands(bands: FloatArray) {
        if (bands.size == targetBands.size) {
            targetBands = bands
            // Smooth interpolation toward actual FFT magnitudes
            for (i in displayBands.indices) {
                val target = targetBands[i]
                displayBands[i] = displayBands[i] * 0.55f + target * 0.45f
            }
            invalidate()
        }
    }

    fun reset() {
        targetBands = FloatArray(AudioVisualizerEngine.BAND_COUNT)
        displayBands.fill(0f)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateShader()
    }

    private fun updateShader() {
        if (width <= 0 || height <= 0) return
        barPaint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(secondaryColor, accentColor, Color.parseColor("#06B6D4")),
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = displayBands.size
        if (count == 0 || width <= 0 || height <= 0) return

        val totalWidth = width.toFloat()
        val gap = totalWidth * 0.012f
        val barWidth = ((totalWidth - gap * (count - 1)) / count).coerceAtLeast(3f)
        val radius = barWidth / 2f
        val maxBarHeight = height.toFloat()
        val minBarHeight = (height * 0.10f).coerceAtLeast(4f)

        for (i in 0 until count) {
            val value = displayBands[i].coerceIn(0f, 1f)
            val barH = (minBarHeight + value * (maxBarHeight - minBarHeight)).coerceAtMost(maxBarHeight)
            val left = i * (barWidth + gap)
            val top = (maxBarHeight - barH) / 2f
            val right = left + barWidth
            val bottom = top + barH

            rect.set(left, top, right, bottom)
            canvas.drawRoundRect(rect, radius, radius, barPaint)
        }
    }
}
