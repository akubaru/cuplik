package io.github.akubaru.cuplik

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot

/** Draws the frozen screen and lets the user circle an area, then adjust its box. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class SelectionView(
    context: Context,
    private val screen: Bitmap,
    private val images: List<ImageCandidate>,
    private val listener: Listener,
) : View(context) {
    interface Listener {
        /** A touch began; controls should get out of the way. */
        fun onTouchStart()

        /** The touch ended with this selection, or none. */
        fun onSelected(box: Box?)

        /** A tap outside the selection. Returns the box to select, if any. */
        fun onTap(x: Int, y: Int): Box?
    }

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minSize = (16 * density).toInt()
    private val reach = (24 * density).toInt()
    private val location = IntArray(2)
    private val path = Path()
    private var stroke = StrokeBounds()
    private var selection: Box? = null
    private var dragStart: Box? = null
    private var handle: Handle? = null
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
        setShadowLayer(3 * density, 0f, 0f, 0x99000000.toInt())
    }
    private val outline = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(2 * density, 0f, 0f, 0x99000000.toInt())
    }
    private val dim = Paint().apply { color = 0x80000000.toInt() }

    override fun onDraw(canvas: Canvas) {
        // Everything is kept in screen pixels, wherever the window ends up.
        getLocationOnScreen(location)
        canvas.translate(-location[0].toFloat(), -location[1].toFloat())
        canvas.drawBitmap(screen, 0f, 0f, null)

        // Prototype aid: green means a real image view, orange means a guess.
        for (image in images) {
            outline.color =
                if (image.confidence == Confidence.CERTAIN) 0xFF34A853.toInt() else 0xFFFBBC04.toInt()
            drawBox(canvas, image.box)
        }
        selection?.let { drawSelection(canvas, it) }
        canvas.drawPath(path, line)
    }

    private fun drawSelection(canvas: Canvas, box: Box) {
        val w = screen.width.toFloat()
        val h = screen.height.toFloat()
        val left = box.left.toFloat()
        val top = box.top.toFloat()
        val right = box.right.toFloat()
        val bottom = box.bottom.toFloat()
        canvas.drawRect(0f, 0f, w, top, dim)
        canvas.drawRect(0f, bottom, w, h, dim)
        canvas.drawRect(0f, top, left, bottom, dim)
        canvas.drawRect(right, top, w, bottom, dim)
        outline.color = Color.WHITE
        drawBox(canvas, box)

        val radius = 6 * density
        val middleX = (left + right) / 2
        val middleY = (top + bottom) / 2
        for (x in floatArrayOf(left, middleX, right)) {
            for (y in floatArrayOf(top, middleY, bottom)) {
                if (x != middleX || y != middleY) canvas.drawCircle(x, y, radius, knob)
            }
        }
    }

    private fun drawBox(canvas: Canvas, box: Box) = canvas.drawRect(
        box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat(), outline
    )

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> begin(event.rawX, event.rawY)
            MotionEvent.ACTION_MOVE -> move(event.rawX, event.rawY)
            MotionEvent.ACTION_UP -> finish()
            MotionEvent.ACTION_CANCEL -> {
                path.rewind()
                select(dragStart)
            }
        }
        invalidate()
        return true
    }

    private fun begin(x: Float, y: Float) {
        downX = x
        downY = y
        moved = false
        dragStart = selection
        handle = selection?.let { BoxEditor.handleAt(it, x.toInt(), y.toInt(), reach) }
        if (handle == null) {
            stroke = StrokeBounds().apply { add(x, y) }
            path.rewind()
            path.moveTo(x, y)
        }
        listener.onTouchStart()
    }

    private fun move(x: Float, y: Float) {
        if (!moved && hypot(x - downX, y - downY) <= touchSlop) return
        moved = true
        val start = dragStart
        val grabbed = handle
        if (start != null && grabbed != null) {
            selection = BoxEditor.drag(
                start, grabbed, (x - downX).toInt(), (y - downY).toInt(),
                screen.width, screen.height, minSize,
            )
        } else {
            selection = null
            stroke.add(x, y)
            path.lineTo(x, y)
        }
    }

    private fun finish() {
        path.rewind()
        select(
            when {
                handle != null -> selection
                moved -> stroke.toBox(screen.width, screen.height, minSize)
                else -> listener.onTap(downX.toInt(), downY.toInt())
            }
        )
    }

    private fun select(box: Box?) {
        selection = box
        keepBackGestureOffHandles(box)
        listener.onSelected(box)
    }

    /** Lets handles at the screen edge be dragged without triggering the back gesture. */
    private fun keepBackGestureOffHandles(box: Box?) {
        getLocationOnScreen(location)
        systemGestureExclusionRects = if (box == null) emptyList() else {
            listOf(box.top, (box.top + box.bottom) / 2, box.bottom).map {
                Rect(0, it - location[1] - reach, width, it - location[1] + reach)
            }
        }
    }
}
