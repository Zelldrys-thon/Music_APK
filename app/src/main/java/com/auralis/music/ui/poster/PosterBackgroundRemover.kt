package com.auralis.music.ui.poster

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Accurate on-device portrait background remover powered by Google ML Kit Selfie Segmentation,
 * with smooth alpha matting along hair/clothing edges and safe fallback for non-portrait photos.
 */
object PosterBackgroundRemover {

    private val segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(options)
    }

    suspend fun removeBackground(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val maxSide = 960
        val ratio = minOf(maxSide.toFloat() / source.width, maxSide.toFloat() / source.height, 1f)
        val w = max(1, (source.width * ratio).toInt())
        val h = max(1, (source.height * ratio).toInt())
        val scaled = if (w != source.width || h != source.height) {
            Bitmap.createScaledBitmap(source, w, h, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val mask = runMlKitSegmentation(scaled)
        if (mask != null) {
            val segmented = applySegmentationMask(scaled, mask)
            if (segmented != null) {
                if (scaled !== source) scaled.recycle()
                return@withContext segmented
            }
        }

        val fallback = fallbackEdgeBarrierCutout(scaled)
        if (scaled !== source) scaled.recycle()
        fallback
    }

    private suspend fun runMlKitSegmentation(bitmap: Bitmap): SegmentationMask? =
        suspendCancellableCoroutine { cont ->
            try {
                val image = InputImage.fromBitmap(bitmap, 0)
                segmenter.process(image)
                    .addOnSuccessListener { mask ->
                        if (cont.isActive) cont.resume(mask)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

    private fun applySegmentationMask(bitmap: Bitmap, mask: SegmentationMask): Bitmap? {
        val w = bitmap.width
        val h = bitmap.height
        val maskW = mask.width
        val maskH = mask.height
        val buffer = mask.buffer
        buffer.rewind()
        val floatBuffer = buffer.asFloatBuffer()

        val maskFloats = FloatArray(maskW * maskH)
        floatBuffer.get(maskFloats)

        // Verify neural mask actually found a person (>= 1.5% foreground)
        val fgCount = maskFloats.count { it > 0.5f }
        if (fgCount < (maskFloats.size * 0.015f)) {
            return null
        }

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        for (y in 0 until h) {
            val my = ((y.toFloat() / h) * maskH).toInt().coerceIn(0, maskH - 1)
            for (x in 0 until w) {
                val mx = ((x.toFloat() / w) * maskW).toInt().coerceIn(0, maskW - 1)
                val conf = maskFloats[my * maskW + mx]
                val idx = y * w + x
                val px = pixels[idx]

                val alpha = when {
                    conf <= 0.22f -> 0
                    conf >= 0.78f -> 255
                    else -> {
                        val t = (conf - 0.22f) / (0.78f - 0.22f)
                        val smooth = t * t * (3f - 2f * t)
                        (smooth * 255f).toInt().coerceIn(0, 255)
                    }
                }
                pixels[idx] = Color.argb(alpha, Color.red(px), Color.green(px), Color.blue(px))
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun fallbackEdgeBarrierCutout(scaled: Bitmap): Bitmap {
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        val visited = BooleanArray(w * h)
        val isBg = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun colorDist(c1: Int, c2: Int): Float {
            val dr = (Color.red(c1) - Color.red(c2)).toFloat()
            val dg = (Color.green(c1) - Color.green(c2)).toFloat()
            val db = (Color.blue(c1) - Color.blue(c2)).toFloat()
            return sqrt(dr * dr + dg * dg + db * db)
        }

        val tlColor = pixels[0]
        val trColor = pixels[w - 1]
        val midTopColor = pixels[w / 2]

        fun minBorderDist(px: Int): Float =
            minOf(colorDist(px, tlColor), colorDist(px, trColor), colorDist(px, midTopColor))

        fun isInsideProtectedBody(x: Int, y: Int): Boolean {
            val nx = x.toFloat() / w.toFloat()
            val ny = y.toFloat() / h.toFloat()
            val dxHead = (nx - 0.50f) / 0.16f
            val dyHead = (ny - 0.30f) / 0.18f
            if (dxHead * dxHead + dyHead * dyHead <= 1.0f) return true
            if (ny >= 0.42f && abs(nx - 0.50f) <= (0.22f + (ny - 0.42f) * 0.18f)) return true
            return false
        }

        fun enqueueSeed(idx: Int) {
            if (!visited[idx]) {
                visited[idx] = true
                isBg[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) enqueueSeed(x)
        for (y in 0 until (h * 0.78f).toInt()) {
            enqueueSeed(y * w)
            enqueueSeed(y * w + (w - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            val currPx = pixels[idx]
            val x = idx % w
            val y = idx / w
            val neighbors = intArrayOf(
                if (x > 0) idx - 1 else -1,
                if (x + 1 < w) idx + 1 else -1,
                if (y > 0) idx - w else -1,
                if (y + 1 < h) idx + w else -1
            )
            for (nIdx in neighbors) {
                if (nIdx < 0 || visited[nIdx]) continue
                if (isInsideProtectedBody(nIdx % w, nIdx / w)) continue
                val nPx = pixels[nIdx]
                if (colorDist(currPx, nPx) <= 26f && minBorderDist(nPx) <= 48f) {
                    visited[nIdx] = true
                    isBg[nIdx] = true
                    queue[tail++] = nIdx
                }
            }
        }

        val outPixels = pixels.copyOf()
        for (i in outPixels.indices) {
            if (isBg[i]) outPixels[i] = Color.TRANSPARENT
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }
}
