package io.github.akubaru.cuplik

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

class NodeSnapshot(val nodes: List<ScreenNode>, val packages: Set<String>, val truncated: Boolean)

/** Copies the visible app nodes, bounded so a huge web page cannot stall the capture. */
object NodeReader {
    private const val MAX_NODES = 4000
    private const val MAX_MILLIS = 1500L

    fun read(windows: List<AccessibilityWindowInfo>): NodeSnapshot {
        val deadline = SystemClock.uptimeMillis() + MAX_MILLIS
        val nodes = ArrayList<ScreenNode>()
        val packages = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { it.root }
            .forEach {
                packages += it.packageName?.toString() ?: "?"
                queue += it
            }

        val rect = Rect()
        while (queue.isNotEmpty()) {
            if (nodes.size >= MAX_NODES || SystemClock.uptimeMillis() > deadline) {
                return NodeSnapshot(nodes, packages, truncated = true)
            }
            val node = queue.removeFirst()
            if (!node.isVisibleToUser) continue
            node.getBoundsInScreen(rect)
            nodes += ScreenNode(
                className = node.className?.toString().orEmpty(),
                box = Box(rect.left, rect.top, rect.right, rect.bottom),
                isLeaf = node.childCount == 0,
                hasText = !node.text.isNullOrBlank(),
                hasDescription = !node.contentDescription.isNullOrBlank(),
                isClickable = node.isClickable,
            )
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return NodeSnapshot(nodes, packages, truncated = false)
    }
}
