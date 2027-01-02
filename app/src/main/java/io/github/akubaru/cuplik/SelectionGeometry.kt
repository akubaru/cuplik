package io.github.akubaru.cuplik

/** Screen rectangle in pixels; right and bottom are exclusive. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width.toLong() * height
    val isEmpty get() = width <= 0 || height <= 0

    fun contains(x: Int, y: Int) = x in left until right && y in top until bottom

    fun clampTo(screenWidth: Int, screenHeight: Int) = Box(
        left.coerceIn(0, screenWidth),
        top.coerceIn(0, screenHeight),
        right.coerceIn(0, screenWidth),
        bottom.coerceIn(0, screenHeight),
    )
}

/** Turns a freehand stroke into the box around it. */
class StrokeBounds {
    private var left = Float.MAX_VALUE
    private var top = Float.MAX_VALUE
    private var right = -Float.MAX_VALUE
    private var bottom = -Float.MAX_VALUE

    fun add(x: Float, y: Float) {
        left = minOf(left, x)
        top = minOf(top, y)
        right = maxOf(right, x)
        bottom = maxOf(bottom, y)
    }

    /** Null when the stroke is too small to be a deliberate selection. */
    fun toBox(screenWidth: Int, screenHeight: Int, minSize: Int): Box? {
        if (right < left) return null
        val box = Box(
            kotlin.math.floor(left).toInt(),
            kotlin.math.floor(top).toInt(),
            kotlin.math.ceil(right).toInt(),
            kotlin.math.ceil(bottom).toInt(),
        ).clampTo(screenWidth, screenHeight)
        return box.takeIf { it.width >= minSize && it.height >= minSize }
    }
}

/** Which sides of the box a drag moves. All four sides means the whole box. */
enum class Handle(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    TOP_LEFT(true, true, false, false),
    TOP_RIGHT(false, true, true, false),
    BOTTOM_LEFT(true, false, false, true),
    BOTTOM_RIGHT(false, false, true, true),
    LEFT(true, false, false, false),
    TOP(false, true, false, false),
    RIGHT(false, false, true, false),
    BOTTOM(false, false, false, true),
    MOVE(true, true, true, true),
}

object BoxEditor {
    /** The handle under a touch, or null when the touch is outside the box. */
    fun handleAt(box: Box, x: Int, y: Int, reach: Int): Handle? {
        if (x < box.left - reach || x > box.right + reach) return null
        if (y < box.top - reach || y > box.bottom + reach) return null
        // Small boxes keep a middle area, so they can still be moved.
        val reachX = minOf(reach, box.width / 3)
        val reachY = minOf(reach, box.height / 3)
        val left = x < box.left + reachX
        val right = x > box.right - reachX
        val top = y < box.top + reachY
        val bottom = y > box.bottom - reachY
        return when {
            left && top -> Handle.TOP_LEFT
            right && top -> Handle.TOP_RIGHT
            left && bottom -> Handle.BOTTOM_LEFT
            right && bottom -> Handle.BOTTOM_RIGHT
            left -> Handle.LEFT
            right -> Handle.RIGHT
            top -> Handle.TOP
            bottom -> Handle.BOTTOM
            else -> Handle.MOVE
        }
    }

    /** Applies a drag to the box as it was when the drag began. */
    fun drag(
        start: Box, handle: Handle, dx: Int, dy: Int,
        screenWidth: Int, screenHeight: Int, minSize: Int,
    ): Box {
        if (handle == Handle.MOVE) {
            val moveX = dx.coerceIn(-start.left, screenWidth - start.right)
            val moveY = dy.coerceIn(-start.top, screenHeight - start.bottom)
            return Box(
                start.left + moveX, start.top + moveY, start.right + moveX, start.bottom + moveY
            )
        }
        return Box(
            if (handle.left) (start.left + dx).coerceIn(0, start.right - minSize) else start.left,
            if (handle.top) (start.top + dy).coerceIn(0, start.bottom - minSize) else start.top,
            if (handle.right) (start.right + dx).coerceIn(start.left + minSize, screenWidth)
            else start.right,
            if (handle.bottom) (start.bottom + dy).coerceIn(start.top + minSize, screenHeight)
            else start.bottom,
        )
    }
}

object BarPlacement {
    /** Top edge for the action bar: below the box, else above it, else inside at the bottom. */
    fun top(box: Box, barHeight: Int, gap: Int, safeTop: Int, safeBottom: Int): Int {
        val below = box.bottom + gap
        if (below + barHeight <= safeBottom) return maxOf(below, safeTop)
        val above = box.top - gap - barHeight
        if (above >= safeTop) return above
        return safeBottom - gap - barHeight
    }
}
