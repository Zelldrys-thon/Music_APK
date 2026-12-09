package com.auralis.music.ui.poster

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.PointF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class PosterLiveCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var theme: PosterTheme = PosterTheme.ALL[3] // Ungu Galaksi default
        set(value) {
            field = value
            invalidate()
        }

    var musicCards: List<PosterMusicCard> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var photoLayer: PosterPhotoLayer = PosterPhotoLayer()
        set(value) {
            field = value
            invalidate()
        }

    var selection: PosterLayerSelection = PosterLayerSelection.None
        set(value) {
            field = value
            invalidate()
        }

    var videoSettings: PosterVideoSettings = PosterVideoSettings()
        set(value) {
            field = value
            invalidate()
        }

    var onPhotoPlaceholderTapped: (() -> Unit)? = null
    var onEmptyCardTapped: ((slotId: String) -> Unit)? = null
    var onSelectionChanged: ((PosterLayerSelection) -> Unit)? = null
    var onPhotoTransformChanged: ((normX: Float, normY: Float, scale: Float) -> Unit)? = null
    var onCardTransformChanged: ((slotId: String, normX: Float, normY: Float, scale: Float) -> Unit)? = null

    private var latestRects: Map<String, PosterSceneRenderer.LayerRect> = emptyMap()
    private val cycleMs = 10_000L
    private var isLooping = false

    private enum class DragMode { NONE, MOVE, RESIZE_CORNER }
    private var dragMode = DragMode.NONE
    private var activeDragKey: String? = null
    private var downX = 0f
    private var downY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var totalMoved = 0f
    private var resizeStartDist = 1f
    private var resizeStartScale = 1f
    private var pinchInProgress = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                if (selection == PosterLayerSelection.None) return false
                pinchInProgress = true
                dragMode = DragMode.NONE
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                applyScaleFactor(detector.scaleFactor)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                pinchInProgress = false
            }
        }
    )

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val desiredH = (w * 16f / 9f).toInt()
        val maxH = MeasureSpec.getSize(heightMeasureSpec)
        val finalH = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST && maxH > 0) {
            minOf(desiredH, maxH)
        } else {
            desiredH
        }
        val finalW = (finalH * 9f / 16f).toInt()
        setMeasuredDimension(finalW, finalH)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cycleDurationMs = (videoSettings.durationSec.coerceIn(5, 20) * 1000L)
        val loopFraction = (SystemClock.uptimeMillis() % cycleDurationMs).toFloat() / cycleDurationMs.toFloat()
        latestRects = PosterSceneRenderer.renderFrame(
            canvas = canvas,
            width = w,
            height = h,
            loopFraction = loopFraction,
            theme = theme,
            musicCards = musicCards,
            photoLayer = photoLayer,
            selection = selection,
            showSelectionOverlay = true,
            motionFrequency = videoSettings.motionFrequency,
            cardStyle = videoSettings.cardStyle,
            customBgBitmap = videoSettings.customBgBitmap
        )

        if (isLooping && visibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isLooping = visibility == VISIBLE
        if (isLooping) postInvalidateOnAnimation()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        isLooping = visibility == VISIBLE && isAttachedToWindow
        if (isLooping) postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        isLooping = false
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (event.pointerCount > 1) {
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastTouchX = event.x
                lastTouchY = event.y
                totalMoved = 0f
                dragMode = DragMode.NONE
                activeDragKey = null

                // Check corner resize handle of currently selected layer first
                val selectedKey = when (val sel = selection) {
                    is PosterLayerSelection.Photo -> if (photoLayer.hasPhoto) "photo" else null
                    is PosterLayerSelection.MusicCard -> sel.slotId
                    PosterLayerSelection.None -> null
                }
                if (selectedKey != null) {
                    val rect = latestRects[selectedKey]
                    if (rect != null && isNearCornerHandle(event.x, event.y, rect)) {
                        dragMode = DragMode.RESIZE_CORNER
                        activeDragKey = selectedKey
                        val local = toLocalRectSpace(event.x, event.y, rect)
                        resizeStartDist = hypot(local.x - rect.centerX, local.y - rect.centerY).coerceAtLeast(10f)
                        resizeStartScale = getScaleForKey(selectedKey)
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }

                // Check layer body hit-test (frontmost photo first, then reverse cards)
                val hitKey = findHitLayerKey(event.x, event.y)
                if (hitKey != null) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    if (hitKey == "photo" && !photoLayer.hasPhoto) {
                        activeDragKey = "photo_placeholder"
                        return true
                    }
                    val hitCard = musicCards.firstOrNull { it.slotId == hitKey }
                    if (hitCard != null && !hitCard.hasTrack) {
                        activeDragKey = "empty_card:$hitKey"
                        return true
                    }
                    val newSelection = if (hitKey == "photo") {
                        PosterLayerSelection.Photo
                    } else {
                        PosterLayerSelection.MusicCard(hitKey)
                    }
                    if (selection != newSelection) {
                        selection = newSelection
                        onSelectionChanged?.invoke(newSelection)
                    }
                    dragMode = DragMode.MOVE
                    activeDragKey = hitKey
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (pinchInProgress) return true
                val dx = event.x - lastTouchX
                val dy = event.y - lastTouchY
                totalMoved += hypot(dx, dy)
                lastTouchX = event.x
                lastTouchY = event.y

                val key = activeDragKey ?: return false
                if (key == "photo_placeholder" || key.startsWith("empty_card:")) return true

                if (dragMode == DragMode.MOVE && width > 0 && height > 0) {
                    val dNormX = dx / width.toFloat()
                    val dNormY = dy / height.toFloat()
                    if (key == "photo") {
                        val nx = (photoLayer.normX + dNormX).coerceIn(0.08f, 0.92f)
                        val ny = (photoLayer.normY + dNormY).coerceIn(0.10f, 0.95f)
                        photoLayer = photoLayer.copy(normX = nx, normY = ny)
                        onPhotoTransformChanged?.invoke(nx, ny, photoLayer.scale)
                    } else {
                        val card = musicCards.firstOrNull { it.slotId == key } ?: return true
                        val nx = (card.normX + dNormX).coerceIn(0.08f, 0.92f)
                        val ny = (card.normY + dNormY).coerceIn(0.08f, 0.92f)
                        musicCards = musicCards.map { if (it.slotId == key) it.copy(normX = nx, normY = ny) else it }
                        onCardTransformChanged?.invoke(key, nx, ny, card.scale)
                    }
                    return true
                } else if (dragMode == DragMode.RESIZE_CORNER) {
                    val rect = latestRects[key] ?: return true
                    val local = toLocalRectSpace(event.x, event.y, rect)
                    val currDist = hypot(local.x - rect.centerX, local.y - rect.centerY).coerceAtLeast(10f)
                    val newScale = (resizeStartScale * (currDist / resizeStartDist)).coerceIn(0.45f, 2.2f)
                    setScaleForKey(key, newScale)
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (totalMoved < 16f && activeDragKey == "photo_placeholder") {
                    onPhotoPlaceholderTapped?.invoke()
                } else if (totalMoved < 16f && activeDragKey?.startsWith("empty_card:") == true) {
                    onEmptyCardTapped?.invoke(activeDragKey!!.removePrefix("empty_card:"))
                } else if (totalMoved < 16f && activeDragKey == null && event.actionMasked == MotionEvent.ACTION_UP) {
                    if (selection != PosterLayerSelection.None) {
                        selection = PosterLayerSelection.None
                        onSelectionChanged?.invoke(PosterLayerSelection.None)
                    }
                }
                dragMode = DragMode.NONE
                activeDragKey = null
            }
        }
        return true
    }

    private fun applyScaleFactor(factor: Float) {
        when (val sel = selection) {
            is PosterLayerSelection.Photo -> if (photoLayer.hasPhoto) {
                setScaleForKey("photo", (photoLayer.scale * factor).coerceIn(0.45f, 2.2f))
            }
            is PosterLayerSelection.MusicCard -> {
                val curr = musicCards.firstOrNull { it.slotId == sel.slotId }?.scale ?: return
                setScaleForKey(sel.slotId, (curr * factor).coerceIn(0.45f, 2.2f))
            }
            PosterLayerSelection.None -> Unit
        }
    }

    private fun getScaleForKey(key: String): Float {
        return if (key == "photo") photoLayer.scale
        else musicCards.firstOrNull { it.slotId == key }?.scale ?: 1f
    }

    private fun setScaleForKey(key: String, newScale: Float) {
        if (key == "photo") {
            photoLayer = photoLayer.copy(scale = newScale)
            onPhotoTransformChanged?.invoke(photoLayer.normX, photoLayer.normY, newScale)
        } else {
            val card = musicCards.firstOrNull { it.slotId == key } ?: return
            musicCards = musicCards.map { if (it.slotId == key) it.copy(scale = newScale) else it }
            onCardTransformChanged?.invoke(key, card.normX, card.normY, newScale)
        }
    }

    private fun findHitLayerKey(x: Float, y: Float): String? {
        latestRects["photo"]?.let { rect ->
            if (isInsideRect(x, y, rect)) return "photo"
        }
        for (card in musicCards.asReversed()) {
            val rect = latestRects[card.slotId] ?: continue
            if (isInsideRect(x, y, rect)) return card.slotId
        }
        return null
    }

    private fun isInsideRect(x: Float, y: Float, r: PosterSceneRenderer.LayerRect): Boolean {
        val local = toLocalRectSpace(x, y, r)
        return local.x in r.left..r.right && local.y in r.top..r.bottom
    }

    private fun isNearCornerHandle(x: Float, y: Float, r: PosterSceneRenderer.LayerRect): Boolean {
        val local = toLocalRectSpace(x, y, r)
        val tol = 36f * resources.displayMetrics.density
        val corners = arrayOf(
            r.left to r.top,
            r.right to r.top,
            r.left to r.bottom,
            r.right to r.bottom
        )
        return corners.any { (cx, cy) -> abs(local.x - cx) <= tol && abs(local.y - cy) <= tol }
    }

    private fun toLocalRectSpace(x: Float, y: Float, r: PosterSceneRenderer.LayerRect): PointF {
        if (r.rotationDeg == 0f) return PointF(x, y)
        val rad = -r.rotationDeg * (PI / 180.0)
        val dx = x - r.centerX
        val dy = y - r.centerY
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat() + r.centerX
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat() + r.centerY
        return PointF(rx, ry)
    }
}
