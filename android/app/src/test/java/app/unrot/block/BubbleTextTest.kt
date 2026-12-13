package app.unrot.block

import org.junit.Assert.assertEquals
import org.junit.Test

class BubbleTextTest {
    private val home = TimedUsage("ig/home", "Home", usedSeconds = 192, limitMinutes = 15)
    private val explore = TimedUsage("ig/explore", "Explore", usedSeconds = 0, limitMinutes = 10)

    @Test fun clockFormat() {
        assertEquals("0:05", BubbleText.clock(5))
        assertEquals("11:48", BubbleText.clock(708))
        assertEquals("1:02:03", BubbleText.clock(3723))
        assertEquals("0:00", BubbleText.clock(-4))
    }

    @Test fun onHomeTheBubbleIsJustATimerIcon() {
        val state = BubbleText.build(12, 30, listOf(home, explore), "ig/home")
        assertEquals("⏱", state.collapsed)
        assertEquals("Today", state.title)
        assertEquals("Home" to "11:48 left", state.rows[1]) // the time shows once expanded
    }

    @Test fun elsewhereTheBubbleIsTheReelCount() {
        assertEquals("🧠 12", BubbleText.build(12, 30, listOf(home, explore), null).collapsed)
    }

    @Test fun expandedListsReelsAndEveryTimer() {
        val rows = BubbleText.build(12, 30, listOf(home, explore), null).rows
        assertEquals(listOf("Reels" to "12 / 30", "Home" to "11:48 left", "Explore" to "10:00 left"), rows)
    }

    @Test fun usedAndNoLimit() {
        assertEquals("Used", BubbleText.longLabel(home.copy(usedSeconds = 900)))
        assertEquals("⏱", BubbleText.build(0, 30, listOf(home.copy(usedSeconds = 901)), "ig/home").collapsed)
        assertEquals("3:12", BubbleText.longLabel(home.copy(limitMinutes = 0)))
    }

    @Test fun appWithoutTimersShowsOnlyReels() {
        assertEquals(listOf("Reels" to "5 / 30"), BubbleText.build(5, 30, emptyList(), null).rows)
    }
}
