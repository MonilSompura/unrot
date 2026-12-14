package app.unrot.detect

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** Copies part of the live accessibility tree into plain [SnapNode]s, with depth and size limits. */
object Snapshot {
    fun of(node: AccessibilityNodeInfo, maxDepth: Int, maxNodes: Int, withText: Boolean = true): SnapNode {
        var remaining = maxNodes
        val rect = Rect()

        fun build(n: AccessibilityNodeInfo, depth: Int): SnapNode {
            remaining--
            n.getBoundsInScreen(rect)
            val bounds = Bounds(rect.left, rect.top, rect.right, rect.bottom)
            val children = ArrayList<SnapNode>()
            if (depth < maxDepth) {
                for (i in 0 until n.childCount) {
                    if (remaining <= 0) break
                    val child = n.getChild(i) ?: continue
                    children += build(child, depth + 1)
                }
            }
            return SnapNode(
                viewId = n.viewIdResourceName,
                className = n.className?.toString(),
                text = if (withText) n.text?.toString() else null,
                desc = if (withText) n.contentDescription?.toString() else null,
                bounds = bounds,
                visible = n.isVisibleToUser,
                children = children,
                selected = n.isSelected,
                scrollable = n.isScrollable,
            )
        }
        return build(node, 0)
    }
}
