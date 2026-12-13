package app.unrot.detect

import app.unrot.block.BubbleText
import app.unrot.block.Budget
import app.unrot.block.TimedUsage
import app.unrot.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * TikTok is timed as a whole app: every screen of both its packages is one timed surface with
 * one limit, it needs no view IDs, and its block covers the full screen.
 */
class WholeAppTimerTest {
    private val config = ParserConfig.parse(File("src/main/assets/parser_ids.json").readText())
    private val byPackage = ParserConfig.byPackage(config)
    private val tiktok = byPackage.getValue("com.zhiliaoapp.musically")
    private val timer = tiktok.wholeAppTimer!!
    private val parser = FeedParser(tiktok)

    private fun node(id: String?, b: Bounds, selected: Boolean = false) =
        SnapNode(id, "android.view.View", null, null, b, visible = true, selected = selected)

    @Test fun parsesAWholeAppTimerWithMorePackages() {
        val json = """{"apps":[{"package":"a.app","otherPackages":["a.app.asia"],"label":"App",
            "timedTabs":[{"key":"app","label":"App","tabIds":[],"defaultMinutes":20}]}]}"""
        val rules = ParserConfig.parse(json)
        val rule = rules.single()
        assertEquals(listOf("a.app", "a.app.asia"), rule.packages)
        assertEquals("a.app/app", rule.wholeAppTimer?.surface)
        assertEquals(20, rule.wholeAppTimer?.defaultMinutes)
        assertEquals(setOf("a.app", "a.app.asia"), ParserConfig.byPackage(rules).keys)
    }

    @Test fun bothPackagesShareOneRuleAndOneSurface() {
        val trill = byPackage.getValue("com.ss.android.ugc.trill")
        assertSame(tiktok, trill)
        assertEquals(timer.surface, FeedParser(trill).tabState(emptyList()).timedTab?.surface)
        // so Today and Limits get one TikTok row, not one per package
        assertEquals(listOf(timer), config.flatMap { it.timedTabs }.filter { it.label == "TikTok" })
    }

    @Test fun everyScreenIsTheTikTokTimer() {
        val t = parser.tabState(emptyList()) // there are no tab IDs to look up
        assertEquals(timer, t.timedTab)
        assertFalse("TikTok is timed, not counted as reels", t.reelTabSelected)
    }

    @Test fun theBlockCoversTheWholeScreen() {
        // No tab bar is kept free, even if bottom nodes that look like tabs were passed in.
        val tab = node("com.zhiliaoapp.musically:id/tab", Bounds(0, 2200, 1080, 2400), selected = true)
        val t = parser.tabState(listOf(tab))
        assertFalse(t.barVisible)
        assertNull(t.barTop)
        assertEquals(timer, t.timedTab)
    }

    @Test fun needsNoViewIdsAndCountsNoReels() {
        assertTrue(parser.tabIds.isEmpty())
        assertFalse(tiktok.countsReels)
        assertNull(parser.findFeed(node("com.zhiliaoapp.musically:id/viewpager", Bounds(0, 0, 1080, 2400)), 1080, 2400))
    }

    @Test fun instagramAndYouTubeAreNotTimedAsAWhole() {
        listOf("com.instagram.android", "com.google.android.youtube").forEach { pkg ->
            val rule = byPackage.getValue(pkg)
            assertNull(pkg, rule.wholeAppTimer)
            assertTrue(pkg, rule.countsReels)
            assertEquals(pkg, TabState.NO_TAB_BAR, FeedParser(rule).tabState(emptyList()))
        }
    }

    @Test fun defaultLimitIs15MinutesSharedByBothPackages() {
        val settings = AppSettings()
        assertEquals(15, settings.limitMinutes(timer))
        assertFalse(Budget.shouldBlockTime(15 * 60 - 1, settings.limitMinutes(timer), true, nowMillis = 10, breakUntilMillis = 0))
        assertTrue(Budget.shouldBlockTime(15 * 60, settings.limitMinutes(timer), true, nowMillis = 10, breakUntilMillis = 0))
        val trillTimer = byPackage.getValue("com.ss.android.ugc.trill").wholeAppTimer!!
        assertEquals(30, settings.copy(timeLimits = mapOf(timer.surface to 30)).limitMinutes(trillTimer))
    }

    @Test fun onTikTokTheBubbleIsTheTimer() {
        val state = BubbleText.build(4, 30, listOf(TimedUsage(timer.surface, "TikTok", usedSeconds = 300, limitMinutes = 15)), timer.surface)
        assertEquals(BubbleText.TIMER_ICON, state.collapsed)
        assertEquals("TikTok" to "10:00 left", state.rows[1])
    }
}
