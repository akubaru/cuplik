package io.github.akubaru.cuplik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoxEditorTest {
    private val box = Box(200, 300, 600, 900)

    private fun drag(handle: Handle, dx: Int, dy: Int) =
        BoxEditor.drag(box, handle, dx, dy, 1000, 2000, minSize = 40)

    @Test
    fun `touch finds corners, sides and the middle`() {
        assertEquals(Handle.TOP_LEFT, BoxEditor.handleAt(box, 190, 290, 50))
        assertEquals(Handle.BOTTOM_RIGHT, BoxEditor.handleAt(box, 610, 910, 50))
        assertEquals(Handle.RIGHT, BoxEditor.handleAt(box, 600, 600, 50))
        assertEquals(Handle.TOP, BoxEditor.handleAt(box, 400, 300, 50))
        assertEquals(Handle.MOVE, BoxEditor.handleAt(box, 400, 600, 50))
        assertNull(BoxEditor.handleAt(box, 800, 600, 50))
    }

    @Test
    fun `small box can still be moved`() {
        assertEquals(Handle.MOVE, BoxEditor.handleAt(Box(100, 100, 160, 160), 130, 130, 50))
    }

    @Test
    fun `corner drag moves only its two sides`() {
        assertEquals(Box(150, 350, 600, 900), drag(Handle.TOP_LEFT, -50, 50))
    }

    @Test
    fun `sides stop at the screen edge and at the minimum size`() {
        assertEquals(Box(200, 300, 1000, 900), drag(Handle.RIGHT, 5000, 0))
        assertEquals(Box(200, 300, 240, 900), drag(Handle.RIGHT, -5000, 0))
        assertEquals(Box(560, 300, 600, 900), drag(Handle.LEFT, 5000, 0))
    }

    @Test
    fun `moving keeps the size at the screen edge`() {
        assertEquals(Box(0, 1400, 400, 2000), drag(Handle.MOVE, -5000, 5000))
    }

    @Test
    fun `bar goes below, then above, then inside`() {
        fun top(box: Box) = BarPlacement.top(box, 100, 10, safeTop = 50, safeBottom = 1900)
        assertEquals(910, top(box))
        assertEquals(890, top(Box(0, 1000, 500, 1850)))
        assertEquals(1790, top(Box(0, 0, 1000, 2000)))
    }
}
