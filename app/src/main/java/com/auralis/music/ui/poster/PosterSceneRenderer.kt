package com.auralis.music.ui.poster

import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared 9:16 Poster Live renderer used by both the live interactive preview Canvas
 * and the 1080x1920 30fps 10s MP4 exporter.
 */
object PosterSceneRenderer {

    data class LayerRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val centerX: Float,
        val centerY: Float,
        val rotationDeg: Float
    )

    private class RenderState {
        val camera3D = Camera()
        val matrix3D = Matrix()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val eqPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val selectionStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            pathEffect = DashPathEffect(floatArrayOf(16f, 10f), 0f)
        }
        val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val handleRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8B5CF6")
            style = Paint.Style.STROKE
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 255, 255, 255)
            typeface = Typeface.DEFAULT
        }
        val placeholderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    }

    private val renderStateLocal = ThreadLocal<RenderState>()
    private fun state(): RenderState {
        var s = renderStateLocal.get()
        if (s == null) {
            s = RenderState()
            renderStateLocal.set(s)
        }
        return s
    }

    fun renderFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        loopFraction: Float,
        theme: PosterTheme,
        musicCards: List<PosterMusicCard>,
        photoLayer: PosterPhotoLayer,
        selection: PosterLayerSelection,
        showSelectionOverlay: Boolean,
        motionFrequency: Float = 1.0f,
        cardStyle: PosterCardStyle = PosterCardStyle.SEMI_3D_GLASS,
        customBgBitmap: android.graphics.Bitmap? = null
    ): Map<String, LayerRect> {
        val st = state()
        val bgPaint = st.bgPaint
        val blobPaint = st.blobPaint
        val eqPaint = st.eqPaint
        val cardBgPaint = st.cardBgPaint
        val cardBorderPaint = st.cardBorderPaint
        val bitmapPaint = st.bitmapPaint
        val fadePaint = st.fadePaint
        val selectionStrokePaint = st.selectionStrokePaint
        val handleFillPaint = st.handleFillPaint
        val handleRingPaint = st.handleRingPaint
        val titlePaint = st.titlePaint
        val subtitlePaint = st.subtitlePaint
        val placeholderPaint = st.placeholderPaint
        val camera3D = st.camera3D
        val matrix3D = st.matrix3D

        val rects = mutableMapOf<String, LayerRect>()
        val freq = motionFrequency.coerceIn(0.4f, 3.0f)
        val phase = loopFraction * 2.0 * PI * freq

        // 1. Background Theme Gradient or Custom VIP Background Image
        if (customBgBitmap != null && !customBgBitmap.isRecycled) {
            val bw = customBgBitmap.width.toFloat().coerceAtLeast(1f)
            val bh = customBgBitmap.height.toFloat().coerceAtLeast(1f)
            val scale = maxOf(width / bw, height / bh)
            val drawW = bw * scale
            val drawH = bh * scale
            val left = (width - drawW) * 0.5f
            val top = (height - drawH) * 0.5f
            canvas.drawBitmap(customBgBitmap, null, RectF(left, top, left + drawW, top + drawH), bitmapPaint)
            bgPaint.shader = null
            bgPaint.color = Color.argb(95, 8, 8, 16)
            canvas.drawRect(0f, 0f, width, height, bgPaint)
        } else {
            bgPaint.shader = LinearGradient(
                0f, 0f, width * 0.4f, height,
                intArrayOf(theme.startColor, theme.midColor, theme.endColor),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height, bgPaint)
        }

        // Drifting luminous music aura blobs
        val blob1X = width * (0.28f + 0.16f * sin(phase).toFloat())
        val blob1Y = height * (0.24f + 0.08f * cos(phase).toFloat())
        val r1 = width * 0.72f
        blobPaint.shader = RadialGradient(
            blob1X, blob1Y, r1,
            intArrayOf(theme.accentGlowColor, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(blob1X, blob1Y, r1, blobPaint)

        val blob2X = width * (0.74f + 0.14f * cos(phase + 1.2).toFloat())
        val blob2Y = height * (0.68f + 0.09f * sin(phase + 0.6).toFloat())
        val r2 = width * 0.68f
        blobPaint.shader = RadialGradient(
            blob2X, blob2Y, r2,
            intArrayOf(theme.accentGlowColor, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(blob2X, blob2Y, r2, blobPaint)

        // Subtle ambient equalizer bars near bottom for music feel
        drawAmbientEqualizer(canvas, width, height, phase, eqPaint)

        // 2. Floating Semi-3D Glass Music/Album Cards (up to 4, behind photo)
        for (card in musicCards) {
            val bobY = height * 0.011f * sin(phase + card.floatPhase).toFloat()
            val cardW = width * 0.42f * card.scale
            val cardH = cardW * 1.42f
            val cx = width * card.normX
            val cy = height * card.normY + bobY
            val left = cx - cardW * 0.5f
            val top = cy - cardH * 0.5f
            val right = cx + cardW * 0.5f
            val bottom = cy + cardH * 0.5f

            val rect = LayerRect(left, top, right, bottom, cx, cy, card.baseRotationDeg)
            rects[card.slotId] = rect

            val tiltSide = if (card.normX < 0.5f) 1f else -1f
            val swayY = 2.6f * sin(phase + card.floatPhase).toFloat()
            val swayX = 1.4f * cos(phase + card.floatPhase).toFloat()
            val rotY = (card.rotYDeg ?: (tiltSide * 10f)) + swayY
            val rotX = card.rotXDeg + swayX

            canvas.save()
            camera3D.save()
            camera3D.setLocation(0f, 0f, -26f)
            camera3D.rotateX(rotX)
            camera3D.rotateY(rotY)
            camera3D.getMatrix(matrix3D)
            camera3D.restore()
            matrix3D.preTranslate(-cx, -cy)
            matrix3D.postTranslate(cx, cy)
            canvas.concat(matrix3D)
            canvas.rotate(card.baseRotationDeg, cx, cy)

            val alphaInt = (card.opacity.coerceIn(0.15f, 1.0f) * 255f).toInt()
            if (alphaInt < 252) {
                val padM = cardW * 0.14f
                val layerId = canvas.saveLayerAlpha(
                    rect.left - padM,
                    rect.top - padM,
                    rect.right + padM,
                    rect.bottom + padM,
                    alphaInt
                )
                drawMusicGlassCard(canvas, rect, card, width, tiltSide, phase, cardStyle, st)
                canvas.restoreToCount(layerId)
            } else {
                drawMusicGlassCard(canvas, rect, card, width, tiltSide, phase, cardStyle, st)
            }
            if (showSelectionOverlay && selection is PosterLayerSelection.MusicCard && selection.slotId == card.slotId) {
                drawSelectionBox(canvas, rect, width, st)
            }
            canvas.restore()
        }

        // 3. User Photo Layer (Frontmost)
        val photoW = width * 0.66f * photoLayer.scale
        val photoH = if (photoLayer.hasPhoto) {
            val bmp = photoLayer.activeBitmap!!
            photoW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat())
        } else {
            photoW * 1.15f
        }
        val photoCx = width * photoLayer.normX
        val photoCy = height * photoLayer.normY
        val pRect = LayerRect(
            left = photoCx - photoW * 0.5f,
            top = photoCy - photoH * 0.5f,
            right = photoCx + photoW * 0.5f,
            bottom = photoCy + photoH * 0.5f,
            centerX = photoCx,
            centerY = photoCy,
            rotationDeg = 0f
        )
        rects["photo"] = pRect

        if (photoLayer.hasPhoto) {
            val bmp = photoLayer.activeBitmap
            if (bmp != null) {
                val dst = RectF(pRect.left, pRect.top, pRect.right, pRect.bottom)
                canvas.drawBitmap(bmp, null, dst, bitmapPaint)

                // Soft floor fade matching theme base color so user blends naturally
                val fadeHeight = (pRect.bottom - pRect.top) * 0.34f
                val fadeTop = pRect.bottom - fadeHeight
                fadePaint.shader = LinearGradient(
                    0f, fadeTop, 0f, pRect.bottom + width * 0.01f,
                    intArrayOf(Color.TRANSPARENT, theme.floorFadeColor),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(pRect.left - 4f, fadeTop, pRect.right + 4f, pRect.bottom + 4f, fadePaint)
            }
        } else {
            drawPhotoPlaceholderCard(canvas, pRect, width, st)
        }

        if (showSelectionOverlay && selection is PosterLayerSelection.Photo && photoLayer.hasPhoto) {
            drawSelectionBox(canvas, pRect, width, st)
        }

        return rects
    }

    private fun drawAmbientEqualizer(canvas: Canvas, w: Float, h: Float, phase: Double, eqPaint: Paint) {
        val barCount = 18
        val totalW = w * 0.72f
        val startX = (w - totalW) * 0.5f
        val barW = totalW / (barCount * 1.8f)
        val step = totalW / barCount
        val baseY = h * 0.96f
        eqPaint.color = Color.argb(38, 255, 255, 255)
        for (i in 0 until barCount) {
            val amp = 0.25f + 0.75f * ((sin(phase * 2.0 + i * 0.55) + 1.0) * 0.5).toFloat()
            val barH = h * 0.045f * amp
            val x = startX + i * step
            canvas.drawRoundRect(
                x, baseY - barH, x + barW, baseY,
                barW * 0.5f, barW * 0.5f, eqPaint
            )
        }
    }

    private fun drawMusicGlassCard(
        canvas: Canvas,
        r: LayerRect,
        card: PosterMusicCard,
        canvasW: Float,
        tiltSide: Float,
        phase: Double,
        cardStyle: PosterCardStyle,
        st: RenderState
    ) {
        val cardBgPaint = st.cardBgPaint
        val cardBorderPaint = st.cardBorderPaint
        val bitmapPaint = st.bitmapPaint
        val titlePaint = st.titlePaint
        val subtitlePaint = st.subtitlePaint
        val cardW = r.right - r.left
        val radius = cardW * 0.11f
        val rectF = RectF(r.left, r.top, r.right, r.bottom)

        // Multi-layered soft 3D drop shadow behind glass slab
        val farShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(
                r.left - tiltSide * cardW * 0.032f,
                r.top + cardW * 0.062f,
                r.right - tiltSide * cardW * 0.032f,
                r.bottom + cardW * 0.062f
            ),
            radius,
            radius,
            farShadowPaint
        )

        // Extruded 3D acrylic glass slab thickness edge
        val edgeDx = -tiltSide * cardW * 0.022f
        val edgeDy = cardW * 0.028f
        val slabRect = RectF(r.left + edgeDx, r.top + edgeDy, r.right + edgeDx, r.bottom + edgeDy)
        val slabPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                slabRect.left, slabRect.top, slabRect.right, slabRect.bottom,
                intArrayOf(Color.argb(120, 210, 214, 240), Color.argb(88, 130, 135, 165)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(slabRect, radius, radius, slabPaint)
        cardBorderPaint.strokeWidth = maxOf(1.2f, canvasW * 0.0022f)
        cardBorderPaint.color = Color.argb(110, 255, 255, 255)
        canvas.drawRoundRect(slabRect, radius, radius, cardBorderPaint)

        // Front translucent face styled by PosterCardStyle
        cardBgPaint.shader = when (cardStyle) {
            PosterCardStyle.NEON_GLOW -> LinearGradient(
                r.left, r.top, r.right, r.bottom,
                intArrayOf(Color.argb(150, 48, 25, 95), Color.argb(125, 16, 20, 45)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            PosterCardStyle.VINYL_FRAME -> LinearGradient(
                r.left, r.top, r.right, r.bottom,
                intArrayOf(Color.argb(185, 24, 24, 30), Color.argb(165, 12, 12, 16)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            PosterCardStyle.MINIMAL_CLEAN -> LinearGradient(
                r.left, r.top, r.right, r.bottom,
                intArrayOf(Color.argb(96, 255, 255, 255), Color.argb(46, 235, 235, 245)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            PosterCardStyle.SEMI_3D_GLASS -> LinearGradient(
                r.left, r.top, r.right, r.bottom,
                intArrayOf(
                    Color.argb(152, 255, 255, 255),
                    Color.argb(74, 232, 232, 248),
                    Color.argb(106, 206, 210, 236)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rectF, radius, radius, cardBgPaint)

        // Crisp specular outer glass bevel border
        cardBorderPaint.strokeWidth = when (cardStyle) {
            PosterCardStyle.NEON_GLOW -> maxOf(2.4f, canvasW * 0.0042f)
            PosterCardStyle.MINIMAL_CLEAN -> maxOf(1.0f, canvasW * 0.0018f)
            else -> maxOf(1.8f, canvasW * 0.0032f)
        }
        cardBorderPaint.color = when (cardStyle) {
            PosterCardStyle.NEON_GLOW -> Color.argb(235, 167, 139, 250)
            PosterCardStyle.VINYL_FRAME -> Color.argb(175, 250, 204, 21)
            PosterCardStyle.MINIMAL_CLEAN -> Color.argb(120, 255, 255, 255)
            PosterCardStyle.SEMI_3D_GLASS -> Color.argb(210, 255, 255, 255)
        }
        canvas.drawRoundRect(rectF, radius, radius, cardBorderPaint)

        val pad = cardW * 0.080f

        // 1. Large rounded square album artwork (starts cleanly near top, no Zellora/dots header)
        val coverTop = r.top + pad
        val coverSize = cardW - pad * 2f
        val coverRect = RectF(r.left + pad, coverTop, r.left + pad + coverSize, coverTop + coverSize)
        val coverRadius = coverSize * 0.09f

        // Subtle 3D shadow under album cover so artwork lifts off the glass
        val coverShadow = RectF(
            coverRect.left + cardW * 0.01f,
            coverRect.top + cardW * 0.022f,
            coverRect.right + cardW * 0.01f,
            coverRect.bottom + cardW * 0.022f
        )
        canvas.drawRoundRect(coverShadow, coverRadius, coverRadius, farShadowPaint)

        val coverBmp = card.coverBitmap
        if (coverBmp != null) {
            canvas.save()
            val clip = Path().apply { addRoundRect(coverRect, coverRadius, coverRadius, Path.Direction.CW) }
            canvas.clipPath(clip)
            canvas.drawBitmap(coverBmp, null, coverRect, bitmapPaint)
            canvas.restore()
        } else {
            val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(85, 139, 92, 246) }
            canvas.drawRoundRect(coverRect, coverRadius, coverRadius, phPaint)
        }
        cardBorderPaint.strokeWidth = maxOf(1f, canvasW * 0.0018f)
        cardBorderPaint.color = Color.argb(130, 255, 255, 255)
        canvas.drawRoundRect(coverRect, coverRadius, coverRadius, cardBorderPaint)

        // 2. Title + Artist + Heart icon
        val heartW = cardW * 0.12f
        val availW = (coverSize - heartW).coerceAtLeast(10f)
        val displayTitle = if (card.hasTrack) card.title else "Kartu ${card.slotNumber}"
        val displayArtist = if (card.hasTrack) card.artist else "Ketuk pilih lagu"

        titlePaint.textSize = (cardW * 0.086f).coerceAtLeast(9.5f)
        val ellipsizedTitle = TextUtils.ellipsize(displayTitle, titlePaint, availW, TextUtils.TruncateAt.END).toString()
        val titleY = coverRect.bottom + cardW * 0.115f
        canvas.drawText(ellipsizedTitle, r.left + pad, titleY, titlePaint)

        subtitlePaint.textSize = (cardW * 0.068f).coerceAtLeast(8f)
        val ellipsizedArtist = TextUtils.ellipsize(displayArtist, subtitlePaint, availW, TextUtils.TruncateAt.END).toString()
        val artistY = titleY + cardW * 0.092f
        canvas.drawText(ellipsizedArtist, r.left + pad, artistY, subtitlePaint)

        val heartPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = (cardW * 0.095f).coerceAtLeast(9.5f)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("♡", r.right - pad, titleY + cardW * 0.032f, heartPaint)

        // 3. Progress bar + timestamps
        val barTop = artistY + cardW * 0.045f
        val barH = maxOf(2f, cardW * 0.014f)
        val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 255, 255) }
        val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(r.left + pad, barTop, r.right - pad, barTop + barH, barH, barH, barTrackPaint)
        canvas.drawRoundRect(
            r.left + pad,
            barTop,
            r.left + pad + coverSize * 0.36f,
            barTop + barH,
            barH,
            barH,
            barFillPaint
        )
        canvas.drawCircle(r.left + pad + coverSize * 0.36f, barTop + barH * 0.5f, barH * 1.45f, barFillPaint)

        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 255, 255, 255)
            textSize = (cardW * 0.052f).coerceAtLeast(7f)
        }
        val timeY = barTop + barH + cardW * 0.064f
        canvas.drawText("1:05", r.left + pad, timeY, timePaint)
        timePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("-2:34", r.right - pad, timeY, timePaint)

        // 4. Crisp mini playback controls (⏮  ⏸  ⏭) cleanly inside bottom padding
        val ctrlY = timeY + cardW * 0.068f
        val cx = r.centerX
        val iconSpread = cardW * 0.18f
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val iconSize = cardW * 0.042f

        // Pause bars in center
        val barW = iconSize * 0.36f
        val gap = iconSize * 0.32f
        canvas.drawRoundRect(cx - gap - barW, ctrlY - iconSize, cx - gap, ctrlY + iconSize, 2f, 2f, iconPaint)
        canvas.drawRoundRect(cx + gap, ctrlY - iconSize, cx + gap + barW, ctrlY + iconSize, 2f, 2f, iconPaint)

        // Prev (left)
        val prevX = cx - iconSpread
        val prevPath = Path().apply {
            moveTo(prevX - iconSize * 0.8f, ctrlY)
            lineTo(prevX + iconSize * 0.5f, ctrlY - iconSize * 0.78f)
            lineTo(prevX + iconSize * 0.5f, ctrlY + iconSize * 0.78f)
            close()
        }
        canvas.drawPath(prevPath, iconPaint)
        canvas.drawRect(prevX - iconSize * 1.05f, ctrlY - iconSize * 0.75f, prevX - iconSize * 0.80f, ctrlY + iconSize * 0.75f, iconPaint)

        // Next (right)
        val nextX = cx + iconSpread
        val nextPath = Path().apply {
            moveTo(nextX + iconSize * 0.8f, ctrlY)
            lineTo(nextX - iconSize * 0.5f, ctrlY - iconSize * 0.78f)
            lineTo(nextX - iconSize * 0.5f, ctrlY + iconSize * 0.78f)
            close()
        }
        canvas.drawPath(nextPath, iconPaint)
        canvas.drawRect(nextX + iconSize * 0.80f, ctrlY - iconSize * 0.75f, nextX + iconSize * 1.05f, ctrlY + iconSize * 0.75f, iconPaint)

        // Natural staggered diagonal light sweep ("sinar kartu") - each card shimmers independently
        val twoPi = 2.0 * PI
        val rawCycle = ((phase * 0.55 + card.slotNumber * 1.75 + card.floatPhase * 0.8) % twoPi + twoPi) % twoPi
        val cycleFrac = (rawCycle / twoPi).toFloat()
        val sweepWindow = 0.36f
        val sparkleBoost = if (cycleFrac < sweepWindow) {
            val t = cycleFrac / sweepWindow
            val sweepStartX = r.left - cardW * 0.45f + (cardW * 1.9f) * t
            val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    sweepStartX, r.top,
                    sweepStartX + cardW * 0.48f, r.bottom,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(88, 255, 255, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.save()
            val cardClip = Path().apply { addRoundRect(rectF, radius, radius, Path.Direction.CW) }
            canvas.clipPath(cardClip)
            canvas.drawRect(rectF, sweepPaint)
            canvas.restore()
            sin(t * PI).toFloat()
        } else {
            0f
        }

        // Bright 4-point star sparkle glint at top-left corner of the 3D glass card
        val gx = r.left + radius * 0.42f
        val gy = r.top + radius * 0.42f
        val gLen = cardW * (0.070f + 0.032f * sparkleBoost)
        val glintAlpha = (190 + (65 * sparkleBoost).toInt()).coerceIn(190, 255)
        val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(glintAlpha, 255, 255, 255)
            strokeWidth = maxOf(1.5f, cardW * 0.011f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(gx - gLen, gy, gx + gLen, gy, glintPaint)
        canvas.drawLine(gx, gy - gLen, gx, gy + gLen, glintPaint)
        canvas.drawCircle(gx, gy, cardW * 0.018f, iconPaint)
    }

    private fun drawPhotoPlaceholderCard(canvas: Canvas, r: LayerRect, canvasW: Float, st: RenderState) {
        val cardBgPaint = st.cardBgPaint
        val selectionStrokePaint = st.selectionStrokePaint
        val placeholderPaint = st.placeholderPaint
        val subtitlePaint = st.subtitlePaint
        val rectF = RectF(r.left, r.top, r.right, r.bottom)
        val radius = canvasW * 0.055f

        cardBgPaint.shader = LinearGradient(
            r.left, r.top, r.right, r.bottom,
            intArrayOf(Color.argb(72, 255, 255, 255), Color.argb(28, 255, 255, 255)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rectF, radius, radius, cardBgPaint)

        selectionStrokePaint.strokeWidth = maxOf(2f, canvasW * 0.004f)
        canvas.drawRoundRect(rectF, radius, radius, selectionStrokePaint)

        placeholderPaint.textSize = canvasW * 0.042f
        canvas.drawText("Foto Kamu", r.centerX, r.centerY - canvasW * 0.015f, placeholderPaint)

        subtitlePaint.textSize = canvasW * 0.030f
        subtitlePaint.textAlign = Paint.Align.CENTER
        canvas.drawText("Ketuk untuk masukkan foto", r.centerX, r.centerY + canvasW * 0.036f, subtitlePaint)
        subtitlePaint.textAlign = Paint.Align.LEFT
    }

    private fun drawSelectionBox(canvas: Canvas, r: LayerRect, canvasW: Float, st: RenderState) {
        val selectionStrokePaint = st.selectionStrokePaint
        val handleFillPaint = st.handleFillPaint
        val handleRingPaint = st.handleRingPaint
        val margin = canvasW * 0.012f
        val left = r.left - margin
        val top = r.top - margin
        val right = r.right + margin
        val bottom = r.bottom + margin
        val strokeW = maxOf(1.6f, canvasW * 0.0030f)
        selectionStrokePaint.strokeWidth = strokeW
        canvas.drawRect(left, top, right, bottom, selectionStrokePaint)

        val handleR = maxOf(5.5f, canvasW * 0.012f)
        handleRingPaint.strokeWidth = maxOf(1.6f, strokeW * 0.85f)
        val corners = arrayOf(
            left to top,
            right to top,
            left to bottom,
            right to bottom
        )
        for ((cx, cy) in corners) {
            canvas.drawCircle(cx, cy, handleR, handleFillPaint)
            canvas.drawCircle(cx, cy, handleR, handleRingPaint)
        }
    }
}
