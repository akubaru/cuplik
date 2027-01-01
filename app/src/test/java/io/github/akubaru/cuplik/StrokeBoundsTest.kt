package io.github.akubaru.cuplik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StrokeBoundsTest {
    private fun stroke(vararg points: Pair<Float, Float>) =
        StrokeBounds().apply { points.forEach { (x, y) -> add(x, y) } }

    @Test
    fun `circle becomes the box around it`() {
        val box = stroke(50f to 10f, 90.4f to 50f, 50f to 90f, 10.6f to 50f).toBox(1000, 2000, 20)
        assertEquals(Box(10, 10, 91, 90), box)
    }

    @Test
    fun `stroke leaving the screen is clamped`() {
        val box = stroke(-30f to -5f, 1200f to 2100f).toBox(1000, 2000, 20)
        assertEquals(Box(0, 0, 1000, 2000), box)
    }

    @Test
    fun `flat line is not a selection`() {
        assertNull(stroke(10f to 100f, 500f to 102f).toBox(1000, 2000, 20))
    }

    @Test
    fun `no points is not a selection`() {
        assertNull(StrokeBounds().toBox(1000, 2000, 20))
    }
}
