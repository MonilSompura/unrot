package app.unrot.detect

/**
 * Finds an app's full-screen short-video feed in a screen snapshot and builds a
 * signature of the reel currently on screen, so a new reel can be told from the same one.
 */
class FeedParser(private val rule: AppRule) {

    fun matchesId(id: String?): Boolean =
        id != null && (id in rule.feedIds || rule.idHints.any { id.contains(it) })

    /** True if [node] is this app's feed and fills the screen (not a small preview shelf). */
    fun isFeed(node: SnapNode, screenW: Int, screenH: Int): Boolean =
        node.visible && matchesId(node.viewId) && isFullScreen(node.bounds, screenW, screenH)

    fun findFeed(root: SnapNode, screenW: Int, screenH: Int): SnapNode? =
        root.walk().firstOrNull { isFeed(it, screenW, screenH) }

    /**
     * Texts and descriptions of the visible nodes in the feed whose centre is on screen: the reel
     * currently showing. Empty if nothing readable. Kept in memory only, never saved or sent.
     */
    fun reelParts(feed: SnapNode, screenW: Int, screenH: Int): List<String> =
        feed.walk()
            .filter { it.visible && it.bounds.centreIsOnScreen(screenW, screenH) && !isProgress(it.className) }
            .mapNotNull { node ->
                listOfNotNull(node.text, node.desc).filter { it.isNotBlank() }.joinToString("|").ifBlank { null }
            }
            .take(MAX_PARTS)
            .toList()

    /**
     * Is the reels list at rest? Looks for the scrolling list in the feed: at rest exactly one
     * reel fills it; during a swipe or a drag that will snap back, two reels share the screen.
     * The list is found by the scrollable flag or by class (YouTube's Shorts list reports
     * scrollable=false but is a RecyclerView). A wrapper like ViewPager2, whose only child is
     * the real RecyclerView, is skipped. [Motion.UNKNOWN] if no list is found.
     */
    fun motion(feed: SnapNode): Motion {
        fun big(n: SnapNode) = n.visible && n.bounds.height >= feed.bounds.height * 0.8 && n.bounds.width >= feed.bounds.width * 0.9
        fun listLike(n: SnapNode) = big(n) && (n.scrollable || LIST_CLASSES.any { n.className?.contains(it) == true })
        val list = feed.walk().firstOrNull { n ->
            listLike(n) && n.children.filter { it.visible }.let { kids -> !(kids.size == 1 && listLike(kids[0])) }
        } ?: return Motion.UNKNOWN
        val pages = list.children.filter {
            it.visible && it.bounds.width >= list.bounds.width * 0.9 && it.bounds.height > list.bounds.height * 0.03
        }
        val h = list.bounds.height
        return when {
            // One reel fills the list (a small extra child like a loading spinner doesn't matter).
            pages.any { it.bounds.height >= h * 0.97 } -> Motion.REST
            // Two or more reels share the screen between them: swiping or dragging.
            pages.size >= 2 && pages.sumOf { it.bounds.height } >= h * 0.9 -> Motion.MOVING
            // Anything else (padding, unusual layout): let "same on two checks" decide rather
            // than risk never counting.
            else -> Motion.UNKNOWN
        }
    }

    /** All tab IDs worth looking up on screen for this app. */
    val tabIds: List<String> get() = rule.reelTabIds + rule.timedTabs.flatMap { it.tabIds }

    /** What the visible bottom tabs say about the screen. [tabs] = snapshots of the tab nodes found. */
    fun tabState(tabs: List<SnapNode>): TabState {
        // An app timed as a whole (TikTok): every screen is its timer, with no tab bar to keep free.
        rule.wholeAppTimer?.let { return TabState(barVisible = false, barTop = null, reelTabSelected = false, timedTab = it) }
        val visible = tabs.filter { it.visible && it.bounds.height > 0 }
        if (visible.isEmpty()) return TabState.NO_TAB_BAR
        val selected = visible.firstOrNull { it.selected }?.viewId
        return TabState(
            barVisible = true,
            barTop = visible.minOf { it.bounds.top },
            reelTabSelected = selected != null && selected in rule.reelTabIds,
            timedTab = rule.timedTabs.firstOrNull { selected != null && selected in it.tabIds },
        )
    }

    companion object {
        const val MAX_PARTS = 40
        private val PROGRESS_CLASSES = listOf("SeekBar", "ProgressBar")
        private val LIST_CLASSES = listOf("RecyclerView", "ViewPager")

        fun isFullScreen(b: Bounds, screenW: Int, screenH: Int): Boolean =
            b.width >= screenW * 0.9 && b.height >= screenH * 0.6

        private fun isProgress(className: String?): Boolean =
            className != null && PROGRESS_CLASSES.any { className.contains(it) }
    }
}

enum class Motion { REST, MOVING, UNKNOWN }

data class TabState(
    val barVisible: Boolean,
    val barTop: Int?,
    val reelTabSelected: Boolean,
    /** The selected tab, if it has its own timer (Instagram Home or Explore), or the whole app's timer (TikTok). */
    val timedTab: TimedTab?,
) {
    companion object {
        val NO_TAB_BAR = TabState(barVisible = false, barTop = null, reelTabSelected = false, timedTab = null)
    }
}
