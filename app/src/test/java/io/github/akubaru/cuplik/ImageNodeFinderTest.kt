package io.github.akubaru.cuplik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageNodeFinderTest {
    private val finder = ImageNodeFinder(1000, 2000, minSize = 100)

    private fun node(
        className: String,
        box: Box,
        isLeaf: Boolean = true,
        hasText: Boolean = false,
        hasDescription: Boolean = false,
        isClickable: Boolean = false,
    ) = ScreenNode(className, box, isLeaf, hasText, hasDescription, isClickable)

    @Test
    fun `native and web images are certain`() {
        val found = finder.find(
            listOf(
                node("android.widget.ImageView", Box(0, 0, 300, 300)),
                node("android.widget.Image", Box(0, 400, 300, 700)),
            )
        )
        assertEquals(listOf(Confidence.CERTAIN, Confidence.CERTAIN), found.map { it.confidence })
    }

    @Test
    fun `icons, buttons and text are ignored`() {
        val found = finder.find(
            listOf(
                node("android.widget.ImageView", Box(0, 0, 60, 60)),
                node("android.widget.ImageButton", Box(0, 0, 300, 300), isClickable = true),
                node("android.view.View", Box(0, 0, 300, 300), hasText = true, isClickable = true),
            )
        )
        assertTrue(found.isEmpty())
    }

    @Test
    fun `described leaf view is only a guess`() {
        val found = finder.find(
            listOf(node("android.view.View", Box(0, 0, 300, 300), hasDescription = true))
        )
        assertEquals(Confidence.MAYBE, found.single().confidence)
    }

    @Test
    fun `partly visible image is cut at the screen edge`() {
        val found = finder.find(listOf(node("android.widget.ImageView", Box(-50, 1800, 500, 2400))))
        assertEquals(Box(0, 1800, 500, 2000), found.single().box)
    }

    @Test
    fun `image fully off screen is dropped`() {
        assertTrue(
            finder.find(listOf(node("android.widget.ImageView", Box(0, 2100, 500, 2600)))).isEmpty()
        )
    }

    @Test
    fun `tap picks the smallest image, certain before guess`() {
        val large = ImageCandidate(Box(0, 0, 1000, 1000), Confidence.CERTAIN, "ImageView")
        val small = ImageCandidate(Box(100, 100, 400, 400), Confidence.CERTAIN, "ImageView")
        val guess = ImageCandidate(Box(150, 150, 260, 260), Confidence.MAYBE, "View")
        val all = listOf(guess, large, small)
        assertEquals(small, finder.pick(all, 200, 200))
        assertEquals(large, finder.pick(all, 900, 900))
        assertNull(finder.pick(all, 500, 1500))
    }
}
