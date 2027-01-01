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
