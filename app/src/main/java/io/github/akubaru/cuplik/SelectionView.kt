package io.github.akubaru.cuplik

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot

/** Draws the frozen screen and turns touches into a stroke or a tap. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class SelectionView(
    context: Context,
    private val screen: Bitmap,
    private val images: List<ImageCandidate>,
    private val onStroke: (Box?) -> Unit,
    private val onTap: (Int, Int) -> Box?,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val location = IntArray(2)
    private val path = Path()
    private var stroke = StrokeBounds()
    private var selection: Box? = null
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val outline = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
    }
    private val dim = Paint().apply { color = 0x80000000.toInt() }

    init {
        tag = TAG
    }

    override fun onDraw(canvas: Canvas) {
        // Everything is kept in screen pixels, wherever the window ends up.
        getLocationOnScreen(location)
        canvas.translate(-location[0].toFloat(), -location[1].toFloat())
        canvas.drawBitmap(screen, 0f, 0f, null)

        // Prototype aid: green means a real image view, orange means a guess.
        for (image in images) {
            outline.color =
                if (image.confidence == Confidence.CERTAIN) 0xFF34A853.toInt() else 0xFFFBBC04.toInt()
            drawBox(canvas, image.box, outline)
        }
        selection?.let { box ->
            val w = screen.width.toFloat()
            val h = screen.height.toFloat()
            canvas.drawRect(0f, 0f, w, box.top.toFloat(), dim)
            canvas.drawRect(0f, box.bottom.toFloat(), w, h, dim)
            canvas.drawRect(0f, box.top.toFloat(), box.left.toFloat(), box.bottom.toFloat(), dim)
            canvas.drawRect(box.right.toFloat(), box.top.toFloat(), w, box.bottom.toFloat(), dim)
            outline.color = Color.WHITE
            drawBox(canvas, box, outline)
        }
        canvas.drawPath(path, line)
    }

    private fun drawBox(canvas: Canvas, box: Box, paint: Paint) = canvas.drawRect(
        box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat(), paint
    )

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                moved = false
                selection = null
                stroke = StrokeBounds().apply { add(downX, downY) }
                path.rewind()
                path.moveTo(downX, downY)
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(event.rawX - downX, event.rawY - downY) > touchSlop) moved = true
                stroke.add(event.rawX, event.rawY)
                path.lineTo(event.rawX, event.rawY)
            }
            MotionEvent.ACTION_UP -> {
                path.rewind()
                if (moved) {
                    selection = stroke.toBox(screen.width, screen.height, (16 * density).toInt())
                    onStroke(selection)
                } else {
                    selection = onTap(downX.toInt(), downY.toInt())
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                path.rewind()
                onStroke(null)
            }
        }
        invalidate()
        return true
    }

    companion object {
        const val TAG = "selection"
    }
}
