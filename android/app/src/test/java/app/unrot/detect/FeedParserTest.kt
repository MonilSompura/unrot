package app.unrot.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedParserTest {
    private val rule = AppRule(
        pkg = "com.instagram.android",
        label = "Instagram Reels",
        feedIds = listOf("com.instagram.android:id/clips_viewer_view_pager"),
        idHints = listOf("clips_viewer"),
    )
    private val parser = FeedParser(rule)
    private val fixture = SnapJson.decode(File("src/test/resources/dumps/instagram_reels_synthetic.json").readText())

    @Test fun findsTheFullScreenFeed() {
        val feed = parser.findFeed(fixture.root, fixture.screenW, fixture.screenH)
        assertEquals("com.instagram.android:id/clips_viewer_view_pager", feed?.viewId)
    }

    @Test fun partsComeOnlyFromTheReelOnScreenAndSkipProgress() {
        val feed = parser.findFeed(fixture.root, fixture.screenW, fixture.screenH)!!
        val parts = parser.reelParts(feed, fixture.screenW, fixture.screenH)
        assertTrue(parts.contains("creator_one"))
        assertFalse("next reel is off screen", parts.contains("creator_two"))
        assertFalse("seek bar text changes every second", parts.any { it.contains("0:03") })
    }

    @Test fun smallPreviewShelfIsNotTheFeed() {
        val shelf = node("com.instagram.android:id/clips_viewer_preview", Bounds(0, 400, 1080, 900))
        assertNull(parser.findFeed(node("root", Bounds(0, 0, 1080, 2400), listOf(shelf)), 1080, 2400))
    }

    @Test fun hintMatchesARenamedId() {
        val feed = node("com.instagram.android:id/clips_viewer_pager_v2", Bounds(0, 0, 1080, 2280))
        assertTrue(parser.isFeed(feed, 1080, 2400))
    }

    @Test fun invisibleFeedIsIgnored() {
        val feed = node(rule.feedIds[0], Bounds(0, 0, 1080, 2280)).copy(visible = false)
        assertFalse(parser.isFeed(feed, 1080, 2400))
    }

    @Test fun dumpRoundTripsThroughJson() {
        assertEquals(fixture, SnapJson.decode(SnapJson.encode(fixture)))
    }

    private fun node(id: String, b: Bounds, kids: List<SnapNode> = emptyList()) =
        SnapNode(viewId = id, className = "android.view.View", text = null, desc = null, bounds = b, visible = true, children = kids)
}
