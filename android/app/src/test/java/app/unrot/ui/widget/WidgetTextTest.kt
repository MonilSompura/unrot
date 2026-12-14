package app.unrot.ui.widget

import app.unrot.block.Budget
import app.unrot.data.AppSettings
import app.unrot.data.Today
import app.unrot.detect.AppRule
import app.unrot.detect.TimedTab
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class WidgetTextTest {
    private val ig = "com.instagram.android"
    private val instagram = AppRule(
        pkg = ig,
        label = "Instagram Reels",
        feedIds = emptyList(),
        idHints = emptyList(),
        timedTabs = listOf(
            TimedTab(ig, "home", "Instagram Home", emptyList(), defaultMinutes = 15),
            TimedTab(ig, "explore", "Instagram Explore", emptyList(), defaultMinutes = 10),
        ),
    )
    private val youtube = AppRule("com.google.android.youtube", "YouTube Shorts", emptyList(), emptyList())
    private val rules = listOf(instagram, youtube)

    private fun today(reels: Int = 0, home: Int = 0, explore: Int = 0) =
        Today("2026-12-14", mapOf(ig to reels), mapOf("$ig/home" to home, "$ig/explore" to explore))

    @Test fun reelsOfTheBudgetWithABarAndTheBrain() {
        val w = WidgetText.build(today(reels = 12), AppSettings(budget = 30), rules)
        assertEquals("12", w.count)
        assertEquals("of 30 reels today", w.caption)
        assertEquals(400, w.progress)
        assertEquals(Budget.Level.NORMAL, w.level)
        assertEquals("🧠", w.emoji)
    }

    @Test fun timeLeftOnHomeAndExplore() {
        assertEquals("Home 11:48 left · Explore 10:00 left", WidgetText.build(today(home = 192), AppSettings(), rules).timers)
    }

    @Test fun overBudgetFillsTheBarAndUsedLimitsSayUsed() {
        val settings = AppSettings(budget = 30, timeLimits = mapOf("$ig/home" to 0))
        val w = WidgetText.build(today(reels = 45, home = 75, explore = 600), settings, rules)
        assertEquals(WidgetText.PROGRESS_MAX, w.progress)
        assertEquals(Budget.Level.USED, w.level)
        assertEquals("Home 1:15 · Explore used", w.timers) // no Home limit: the time used, as in the app
    }

    @Test fun warningFromSeventyPercent() {
        assertEquals(Budget.Level.WARNING, WidgetText.build(today(reels = 21), AppSettings(budget = 30), rules).level)
    }

    @Test fun brainFadesWithReels() {
        assertEquals("💀", WidgetText.build(today(reels = 200), AppSettings(budget = 200), rules).emoji)
    }

    @Test fun appsWithoutTimedTabsShowNoTimers() {
        val w = WidgetText.build(today(reels = 3), AppSettings(), listOf(youtube))
        assertEquals("", w.timers)
        assertEquals("Unrot: 3 of 30 reels today.", w.description)
    }

    @Test fun descriptionReadsEverything() {
        assertEquals(
            "Unrot: 12 of 30 reels today. Home 11:48 left. Explore 10:00 left.",
            WidgetText.build(today(reels = 12, home = 192), AppSettings(), rules).description,
        )
    }

    @Test fun redrawsAMinuteAfterTheNextMidnight() {
        val zone = ZoneId.of("Europe/Berlin")
        fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        assertEquals(at("2026-12-15T00:01"), WidgetText.newDayRedrawAt(at("2026-12-14T23:59:30"), zone))
        assertEquals(at("2026-12-15T00:01"), WidgetText.newDayRedrawAt(at("2026-12-14T08:00"), zone))
        assertEquals("just after midnight: the next one", at("2026-12-16T00:01"), WidgetText.newDayRedrawAt(at("2026-12-15T00:00:30"), zone))
    }
}
