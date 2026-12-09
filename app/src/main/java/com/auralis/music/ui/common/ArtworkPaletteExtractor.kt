package com.auralis.music.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ArtworkPalette(
    val accentColor: Int,
    val ambientStart: Int,
    val ambientMid: Int,
    val ambientEnd: Int,
    val onAccentColor: Int
) {
    companion object {
        val DEFAULT = ArtworkPalette(
            accentColor = Color.parseColor("#8B5CF6"),
            ambientStart = Color.parseColor("#2E211842"),
            ambientMid = Color.parseColor("#18120F24"),
            ambientEnd = Color.parseColor("#090910"),
            onAccentColor = Color.WHITE
        )
    }
}

object ArtworkPaletteExtractor {

    private val cache = LruCache<String, ArtworkPalette>(32)

    suspend fun extract(context: Context, imageUrl: String): ArtworkPalette {
        if (imageUrl.isBlank()) return ArtworkPalette.DEFAULT
        cache.get(imageUrl)?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(96, 96)
                    .allowHardware(false)
                    .build()

                val result = context.imageLoader.execute(request)
                val bitmap = (result as? SuccessResult)?.drawable?.toBitmap()
                    ?: return@withContext ArtworkPalette.DEFAULT

                val palette = computePalette(bitmap)
                cache.put(imageUrl, palette)
                palette
            } catch (_: Exception) {
                ArtworkPalette.DEFAULT
            }
        }
    }

    private fun computePalette(bitmap: Bitmap): ArtworkPalette {
        val hsl = FloatArray(3)
        var bestAccent = ArtworkPalette.DEFAULT.accentColor
        var bestScore = -1f

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0

        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)

        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) > 180) {
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)
                    rSum += r
                    gSum += g
                    bSum += b
                    count++

                    ColorUtils.colorToHSL(pixel, hsl)
                    val sat = hsl[1]
                    val lum = hsl[2]
                    // Prefer vivid, mid-luminance colors that read well on dark glass
                    if (lum in 0.25f..0.78f && sat > 0.2f) {
                        val score = sat * 2.0f + (1f - kotlin.math.abs(lum - 0.55f))
                        if (score > bestScore) {
                            bestScore = score
                            bestAccent = pixel
                        }
                    }
                }
                x += stepX
            }
            y += stepY
        }

        val avgColor = if (count > 0) {
            Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
        } else {
            bestAccent
        }

        // Ensure accent is bright enough for dark glass readability
        ColorUtils.colorToHSL(bestAccent, hsl)
        hsl[1] = hsl[1].coerceIn(0.45f, 0.90f)
        hsl[2] = hsl[2].coerceIn(0.55f, 0.72f)
        val readableAccent = ColorUtils.HSLToColor(hsl)

        // Ambient start: deep, atmospheric version of avg/accent color
        ColorUtils.colorToHSL(avgColor, hsl)
        hsl[1] = hsl[1].coerceIn(0.30f, 0.75f)
        hsl[2] = 0.16f
        val ambientStart = ColorUtils.HSLToColor(hsl)

        hsl[2] = 0.08f
        val ambientMid = ColorUtils.HSLToColor(hsl)

        val onAccent = if (ColorUtils.calculateLuminance(readableAccent) > 0.45) {
            Color.BLACK
        } else {
            Color.WHITE
        }

        return ArtworkPalette(
            accentColor = readableAccent,
            ambientStart = ambientStart,
            ambientMid = ambientMid,
            ambientEnd = Color.parseColor("#080B12"),
            onAccentColor = onAccent
        )
    }
}
