package app.unrot.detect

/** Screen rectangle in pixels. Our own type so parser logic runs in plain JVM unit tests. */
data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centreX: Int get() = (left + right) / 2
    val centreY: Int get() = (top + bottom) / 2

    fun centreIsOnScreen(screenW: Int, screenH: Int): Boolean =
        centreX in 0 until screenW && centreY in 0 until screenH
}

/** A snapshot of one accessibility node and its children, detached from Android. */
data class SnapNode(
    val viewId: String?,
    val className: String?,
    val text: String?,
    val desc: String?,
    val bounds: Bounds,
    val visible: Boolean,
    val children: List<SnapNode> = emptyList(),
    val selected: Boolean = false,
    val scrollable: Boolean = false,
) {
    /** Never prints on-screen text, so a log line can't leak it. */
    override fun toString(): String = "SnapNode(id=$viewId, cls=$className, kids=${children.size})"

    /** This node and all its descendants, depth first. */
    fun walk(): Sequence<SnapNode> = sequence {
        yield(this@SnapNode)
        for (child in children) yieldAll(child.walk())
    }
}
