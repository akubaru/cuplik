package io.github.akubaru.cuplik

/** The parts of an accessibility node that matter for finding images. */
data class ScreenNode(
    val className: String,
    val box: Box,
    val isLeaf: Boolean,
    val hasText: Boolean,
    val hasDescription: Boolean,
    val isClickable: Boolean,
)

enum class Confidence { CERTAIN, MAYBE }

data class ImageCandidate(val box: Box, val confidence: Confidence, val className: String)

/** Decides which nodes are images. [minSize] filters out icons. */
class ImageNodeFinder(
    private val screenWidth: Int,
    private val screenHeight: Int,
    private val minSize: Int,
) {
    fun find(nodes: List<ScreenNode>): List<ImageCandidate> = nodes.mapNotNull { node ->
        val box = node.box.clampTo(screenWidth, screenHeight)
        if (box.width < minSize || box.height < minSize) return@mapNotNull null
        val confidence = classify(node) ?: return@mapNotNull null
        ImageCandidate(box, confidence, node.className)
    }.distinctBy { it.box to it.confidence }

    /** Certain matches win over guesses; within each group the smallest box wins. */
    fun pick(candidates: List<ImageCandidate>, x: Int, y: Int): ImageCandidate? =
        candidates.filter { it.box.contains(x, y) }
            .minWithOrNull(compareBy({ it.confidence }, { it.box.area }))

    private fun classify(node: ScreenNode): Confidence? {
        val name = node.className.substringAfterLast('.')
        return when {
            // android.widget.Image is how WebView reports <img>.
            name == "Image" || name.endsWith("ImageView") -> Confidence.CERTAIN
            node.isLeaf && !node.hasText && (node.hasDescription || node.isClickable) &&
                name !in CONTROLS -> Confidence.MAYBE
            else -> null
        }
    }

    private companion object {
        val CONTROLS = setOf(
            "Button", "ImageButton", "EditText", "TextView", "CheckBox", "Switch",
            "RadioButton", "SeekBar", "ProgressBar", "ToggleButton", "Spinner",
        )
    }
}
