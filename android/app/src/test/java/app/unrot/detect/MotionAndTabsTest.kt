package app.unrot.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MotionAndTabsTest {
    private val rules = ParserConfig.parse(File("src/main/assets/parser_ids.json").readText()).associateBy { it.pkg }
    private val ig = FeedParser(rules.getValue("com.instagram.android"))
    private val yt = FeedParser(rules.getValue("com.google.android.youtube"))

    private fun node(b: Bounds, kids: List<SnapNode> = emptyList(), scrollable: Boolean = false, id: String? = null, selected: Boolean = false) =
        SnapNode(id, "android.view.View", null, null, b, visible = true, children = kids, selected = selected, scrollable = scrollable)

    private fun feed(vararg pages: Bounds) =
        node(Bounds(0, 0, 1080, 2200), listOf(node(Bounds(0, 0, 1080, 2200), pages.map { node(it) }, scrollable = true)))

    // ---- motion

    @Test fun oneReelFillingTheListIsAtRest() {
        assertEquals(Motion.REST, yt.motion(feed(Bounds(0, 0, 1080, 2200))))
    }

    @Test fun twoReelsSharingTheScreenIsMoving() {
        // dragging: the current reel slid down 600px, the previous one shows above it
        assertEquals(Motion.MOVING, yt.motion(feed(Bounds(0, 0, 1080, 600), Bounds(0, 600, 1080, 2200))))
    }

    @Test fun aSmallExtraChildDoesNotStopRest() {
        assertEquals(Motion.REST, yt.motion(feed(Bounds(0, 0, 1080, 2200), Bounds(0, 2100, 1080, 2200))))
    }

    @Test fun youtubeListIsFoundByClassEvenIfNotScrollable() {
        val page = SnapNode(null, "android.widget.FrameLayout", null, null, Bounds(0, 63, 1080, 2211), true)
        val recycler = SnapNode("com.google.android.youtube:id/reel_recycler", "android.support.v7.widget.RecyclerView", null, null, Bounds(0, 63, 1080, 2211), true, listOf(page))
        assertEquals(Motion.REST, yt.motion(recycler))
        val half1 = page.copy(bounds = Bounds(0, 63, 1080, 900))
        val half2 = page.copy(bounds = Bounds(0, 900, 1080, 2211))
        assertEquals(Motion.MOVING, yt.motion(recycler.copy(children = listOf(half1, half2))))
    }

    @Test fun viewPager2WrapperIsSkipped() {
        val full = Bounds(0, 0, 1080, 2200)
        val recycler = SnapNode(null, "androidx.recyclerview.widget.RecyclerView", null, null, full, true,
            listOf(node(Bounds(0, 0, 1080, 1000)), node(Bounds(0, 1000, 1080, 2200))))
        val pager = SnapNode("x:id/pager", "androidx.viewpager2.widget.ViewPager2", null, null, full, true, listOf(recycler))
        assertEquals(Motion.MOVING, ig.motion(pager)) // not REST just because the RecyclerView fills the pager
    }

    @Test fun noScrollableListMeansUnknown() {
        assertEquals(Motion.UNKNOWN, yt.motion(node(Bounds(0, 0, 1080, 2200), listOf(node(Bounds(0, 0, 1080, 2200))))))
    }

    @Test fun oneOffsetReelIsUnknownNotMoving() {
        // could be padding; must not block counting forever
        assertEquals(Motion.UNKNOWN, yt.motion(feed(Bounds(0, 300, 1080, 2200))))
    }

    // ---- tabs (real Instagram layouts from a Samsung phone, text removed)

    private fun tabsIn(fixture: String, parser: FeedParser): TabState {
        val dump = SnapJson.decode(File("src/test/resources/dumps/$fixture").readText())
        return parser.tabState(dump.root.walk().filter { it.viewId in parser.tabIds }.toList())
    }

    @Test fun instagramHomeIsTheHomeTimer() {
        val t = tabsIn("instagram_home_tab.json", ig)
        assertTrue(t.barVisible)
        assertEquals("com.instagram.android/home", t.timedTab?.surface)
        assertFalse(t.reelTabSelected)
        assertEquals(2752, t.barTop)
    }

    @Test fun instagramExploreIsTheExploreTimer() {
        val t = tabsIn("instagram_explore_tab.json", ig)
        assertEquals("com.instagram.android/explore", t.timedTab?.surface)
        assertEquals(2752, t.barTop)
    }

    @Test fun messagesTabIsNotBlocked() {
        // Home and Explore tabs visible but not selected (Messages is selected instead)
        val tabs = listOf(
            node(Bounds(70, 2752, 330, 2920), id = "com.instagram.android:id/feed_tab"),
            node(Bounds(850, 2752, 1110, 2920), id = "com.instagram.android:id/search_tab"),
        )
        val t = ig.tabState(tabs)
        assertTrue(t.barVisible)
        assertEquals(null, t.timedTab)
        assertFalse(t.reelTabSelected)
    }

    @Test fun reelsTabIsAReelTab() {
        val t = ig.tabState(listOf(node(Bounds(330, 2752, 590, 2920), id = "com.instagram.android:id/clips_tab", selected = true)))
        assertTrue(t.reelTabSelected)
        assertEquals(null, t.timedTab) // Reels use the reel counter, not a timer
    }

    @Test fun noTabsOnScreenMeansNoTabBar() {
        assertEquals(TabState.NO_TAB_BAR, ig.tabState(emptyList()))
        assertEquals(TabState.NO_TAB_BAR, yt.tabState(emptyList()))
    }
}
