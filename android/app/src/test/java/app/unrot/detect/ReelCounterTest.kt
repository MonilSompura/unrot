package app.unrot.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelCounterTest {
    private val yt = "com.google.android.youtube"
    private val ig = "com.instagram.android"
    private val buttons = listOf("Save", "Share this video", "Remix", "Subscribe")

    private fun reel(id: String, vararg extra: String) =
        buttons + listOf("@channel_$id", "title $id", "liked by ${id.hashCode()}") + extra

    @Test fun firstReelCounts() {
        assertTrue(ReelCounter().onFeedSettled(yt, reel("a")))
    }

    @Test fun newReelCountsWithoutAnyScrollEvent() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"))
        assertTrue(c.onFeedSettled(yt, reel("b")))
    }

    @Test fun sameReelCheckedAgainDoesNotCount() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"))
        assertFalse(c.onFeedSettled(yt, reel("a")))
    }

    @Test fun likeTapChangesOneTextAndDoesNotCount() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a") + listOf("comments 10", "sound x", "#tag"))
        val liked = reel("a").map { if (it.startsWith("liked")) "liked by you and others" else it } + listOf("comments 10", "sound x", "#tag")
        assertFalse(c.onFeedSettled(yt, liked))
    }

    @Test fun overlayHidingAndShowingDoesNotCount() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"))
        assertFalse(c.onFeedSettled(yt, listOf("@channel_a", "title a")))
        assertFalse(c.onFeedSettled(yt, reel("a")))
    }

    @Test fun midSwipeScreenDoesNotHideTheNextReel() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"))
        assertFalse(c.onFeedSettled(yt, reel("a") + listOf("@channel_b", "title b", "liked by 42")))
        assertTrue(c.onFeedSettled(yt, reel("b")))
    }

    @Test fun emptyOrUnreadableScreenIsIgnored() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"))
        assertFalse(c.onFeedSettled(yt, emptyList()))
        assertFalse(c.onFeedSettled(yt, null))
        assertFalse(c.onFeedSettled(yt, reel("a")))
    }

    @Test fun leavingAndReturningToTheSameReelDoesNotCount() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"))
        // (feed not found while on another tab: the service just doesn't call the counter)
        assertFalse(c.onFeedSettled(yt, reel("a")))
    }

    @Test fun sameCreatorDifferentReelCounts() {
        val c = ReelCounter()
        c.onFeedSettled(yt, buttons + listOf("@same", "Go to channel @same", "title one", "liked 10", "comments 3"))
        assertTrue(c.onFeedSettled(yt, buttons + listOf("@same", "Go to channel @same", "title two", "liked 99", "comments 7")))
    }

    @Test fun learnsButtonLabelsSoReelsWithLittleTextStillCount() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"))
        c.onFeedSettled(yt, reel("bb")) // very different: learns the shared button labels
        // Only 1 identifying text each, 4 shared buttons: without learning this would look the same.
        c.onFeedSettled(yt, buttons + "only x")
        assertTrue(c.onFeedSettled(yt, buttons + "only y"))
    }

    @Test fun appsAreTrackedSeparately() {
        val c = ReelCounter()
        c.onFeedSettled(ig, reel("a"))
        assertTrue(c.onFeedSettled(yt, reel("a")))
    }

    @Test fun tenDifferentReelsWithRepeatedChecksCountTen() {
        val c = ReelCounter()
        var counted = 0
        for (i in 1..10) {
            repeat(3) { if (c.onFeedSettled(yt, reel("r$i"))) counted++ } // ~3 checks while each plays
        }
        assertEquals(10, counted)
    }

    // ---- motion (partial swipes)

    @Test fun dragThatSnapsBackDoesNotCount() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"), Motion.REST)
        // finger slides down: the previous reel's texts appear at the top, current one moves down
        assertFalse(c.onFeedSettled(yt, listOf("@channel_prev", "title prev", "liked by 7") + reel("a").take(3), Motion.MOVING))
        assertFalse(c.onFeedSettled(yt, reel("a"), Motion.REST)) // snapped back
    }

    @Test fun fullSwipeCountsOnceItRests() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a"), Motion.REST)
        assertFalse(c.onFeedSettled(yt, reel("a") + reel("b"), Motion.MOVING))
        assertTrue(c.onFeedSettled(yt, reel("b"), Motion.REST))
    }

    @Test fun unknownMotionNeedsTheSameScreenTwice() {
        val c = ReelCounter()
        assertFalse(c.onFeedSettled(yt, reel("a"), Motion.UNKNOWN))
        assertTrue(c.onFeedSettled(yt, reel("a"), Motion.UNKNOWN))
        // a changing mid-drag screen never stays the same, so it never counts
        assertFalse(c.onFeedSettled(yt, reel("a").take(4) + "@channel_prev", Motion.UNKNOWN))
        assertFalse(c.onFeedSettled(yt, reel("a").take(5) + "title prev", Motion.UNKNOWN))
        // back at rest on the same reel
        assertFalse(c.onFeedSettled(yt, reel("a"), Motion.UNKNOWN))
        assertFalse(c.onFeedSettled(yt, reel("a"), Motion.UNKNOWN))
    }

    // Regression, seen on YouTube 21.18 (2026-12-14): a mid-swipe frame showing only "Subscribe"
    // became the reference, so every later Short (which also shows "Subscribe") looked the same.
    @Test fun loneSharedLabelBetweenReelsDoesNotStopCounting() {
        val c = ReelCounter()
        val a = listOf("Subscribe", "@chan_a", "title a", "likes 1", "comments 2", "sound a", "Save", "Share", "Remix")
        val b = listOf("Subscribe", "@chan_b", "title b", "likes 3", "comments 4", "sound b", "Save", "Share", "Remix", "#tag")
        val d = listOf("Subscribe", "@chan_d", "title d", "likes 5", "comments 6", "sound d", "Save", "Share", "Remix")
        assertTrue(c.onFeedSettled(yt, a))
        assertFalse(c.onFeedSettled(yt, listOf("Subscribe"))) // transition frame
        assertTrue(c.onFeedSettled(yt, b))
        assertFalse(c.onFeedSettled(yt, listOf("Subscribe")))
        assertTrue(c.onFeedSettled(yt, d))
    }

    @Test fun overlayHiddenSubsetIsNotTakenAsReference() {
        val c = ReelCounter()
        c.onFeedSettled(yt, reel("a") + listOf("x1", "x2", "x3"))
        assertFalse(c.onFeedSettled(yt, listOf("@channel_a", "title a"))) // overlay hidden
        assertTrue(c.onFeedSettled(yt, reel("b") + listOf("y1", "y2", "y3"))) // next reel still counts
    }
}
