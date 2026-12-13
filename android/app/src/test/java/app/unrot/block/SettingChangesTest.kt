package app.unrot.block

import app.unrot.block.SettingChanges.Limit
import app.unrot.block.SettingChanges.Outcome
import app.unrot.block.SettingChanges.Pending
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SettingChangesTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val tomorrow = today.plusDays(1)
    private val home = Limit.Minutes("com.instagram.android/home", defaultMinutes = 15)

    private fun decide(limit: Limit, current: Int, requested: Int, setup: Boolean = false) =
        SettingChanges.decide(limit, current, requested, today, setup)

    @Test fun raisingTheReelBudgetWaitsUntilTomorrow() {
        assertEquals(Outcome.Later(Pending(35, tomorrow)), decide(Limit.Reels, 30, 35))
    }

    @Test fun loweringTheReelBudgetAppliesNow() {
        assertEquals(Outcome.Now(25), decide(Limit.Reels, 30, 25))
    }

    @Test fun backToTodaysValueDropsTheWaitingChange() {
        // Now with today's value: nothing changes and any waiting change is dropped.
        assertEquals(Outcome.Now(30), decide(Limit.Reels, 30, 30))
    }

    @Test fun timeLimits() {
        assertEquals("more minutes waits", Outcome.Later(Pending(20, tomorrow)), decide(home, 15, 20))
        assertEquals("fewer minutes applies now", Outcome.Now(10), decide(home, 15, 10))
        assertEquals("Off (no limit) waits", Outcome.Later(Pending(0, tomorrow)), decide(home, 5, 0))
        assertEquals("from Off to a limit applies now", Outcome.Now(5), decide(home, 0, 5))
        assertEquals(Outcome.Now(0), decide(home, 0, -5))
    }

    @Test fun switches() {
        assertEquals("blocking off waits", Outcome.Later(Pending(0, tomorrow)), decide(Limit.Blocking, 1, 0))
        assertEquals("blocking on applies now", Outcome.Now(1), decide(Limit.Blocking, 0, 1))
        assertEquals("Beast Mode off waits", Outcome.Later(Pending(0, tomorrow)), decide(Limit.BeastMode, 1, 0))
        assertEquals("Beast Mode on applies now", Outcome.Now(1), decide(Limit.BeastMode, 0, 1))
    }

    /** Presses − / + like the Limits screen does, keeping today's value and the waiting change. */
    private class Stepper(val limit: Limit, var current: Int, val today: LocalDate) {
        var pending: Pending? = null

        fun press(delta: Int) {
            val target = SettingChanges.stepTarget(current, pending, delta)
            when (val o = SettingChanges.decide(limit, current, target, today, inSetup = false)) {
                is Outcome.Now -> {
                    current = o.value
                    pending = null
                }
                is Outcome.Later -> pending = o.pending
            }
        }
    }

    @Test fun stepperRaisesTomorrowAndLowersNow() {
        val reels = Stepper(Limit.Reels, current = 30, today = today)
        reels.press(+5)
        reels.press(+5)
        assertEquals(30, reels.current)
        assertEquals(Pending(40, tomorrow), reels.pending)
        reels.press(-5)
        assertEquals("walks the waiting change back", Pending(35, tomorrow), reels.pending)
        reels.press(-5)
        assertEquals(30, reels.current)
        assertNull("back to today's value: nothing waits", reels.pending)
        reels.press(-5)
        assertEquals("lower applies at once", 25, reels.current)
        reels.press(+5)
        assertEquals(25, reels.current)
        assertEquals(Pending(30, tomorrow), reels.pending)
        reels.press(-10)
        assertEquals("tightening cancels the waiting change", 20, reels.current)
        assertNull(reels.pending)
    }

    @Test fun stepperDownToOffAndBack() {
        val tab = Stepper(home, current = 10, today = today)
        tab.press(-5)
        assertEquals(5, tab.current)
        tab.press(-5)
        assertEquals("Off waits for tomorrow", Pending(0, tomorrow), tab.pending)
        assertEquals(5, tab.current)
        tab.press(+5)
        assertEquals(5, tab.current)
        assertNull(tab.pending)
    }

    @Test fun duringSetupEveryChangeAppliesNow() {
        assertEquals(Outcome.Now(35), decide(Limit.Reels, 30, 35, setup = true))
        assertEquals(Outcome.Now(0), decide(home, 15, 0, setup = true))
        assertEquals(Outcome.Now(0), decide(Limit.BeastMode, 1, 0, setup = true))
    }

    @Test fun setupIsTheFirst24Hours() {
        val first = 1_000_000L
        assertTrue(SettingChanges.inSetup(first, first))
        assertTrue(SettingChanges.inSetup(first, first + SettingChanges.SETUP_MS - 1))
        assertFalse(SettingChanges.inSetup(first, first + SettingChanges.SETUP_MS))
        assertFalse("a clock behind the first launch isn't setup", SettingChanges.inSetup(first, first - 1))
    }

    @Test fun valuesStayInRange() {
        assertEquals(Outcome.Now(Budget.MIN_BUDGET), decide(Limit.Reels, Budget.MIN_BUDGET, 0))
        assertEquals(Outcome.Now(Budget.MAX_BUDGET), decide(Limit.Reels, Budget.MAX_BUDGET, Budget.MAX_BUDGET + 5))
        assertEquals(Outcome.Later(Pending(Budget.MAX_TIME_MINUTES, tomorrow)), decide(home, 175, 500))
    }

    @Test fun looserMeans() {
        assertTrue(SettingChanges.loosens(Limit.Reels, 30, 31))
        assertFalse(SettingChanges.loosens(Limit.Reels, 31, 30))
        assertTrue("0 minutes is no limit", SettingChanges.loosens(home, 180, 0))
        assertFalse(SettingChanges.loosens(home, 0, 180))
        assertTrue(SettingChanges.loosens(Limit.Blocking, 1, 0))
        assertFalse(SettingChanges.loosens(Limit.Blocking, 0, 0))
    }

    @Test fun waitingChangesApplyOnTheirDay() {
        val pending = mapOf(Limit.Reels.key to Pending(35, tomorrow), home.key to Pending(0, today))
        assertEquals(setOf(home.key), SettingChanges.due(pending, today).keys)
        assertEquals(pending, SettingChanges.due(pending, tomorrow))
        assertEquals("a later day still applies them", pending, SettingChanges.due(pending, tomorrow.plusDays(3)))
        assertTrue(SettingChanges.due(pending, today.minusDays(1)).isEmpty())
    }

    @Test fun notes() {
        assertEquals("Changes to 45 tomorrow", SettingChanges.note(Limit.Reels, 45))
        assertEquals("Changes to 20 min tomorrow", SettingChanges.note(home, 20))
        assertEquals("Turns off tomorrow", SettingChanges.note(home, 0))
        assertEquals("Turns off tomorrow", SettingChanges.note(Limit.Blocking, 0))
        assertEquals("Turns off tomorrow", SettingChanges.note(Limit.BeastMode, 0))
    }

    @Test fun keysAreStableAndDistinct() {
        assertEquals("minutes|com.instagram.android/home", home.key)
        val keys = listOf(Limit.Reels, home, Limit.Minutes("x/explore", 10), Limit.Blocking, Limit.BeastMode).map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun pendingRoundTrip() {
        val p = Pending(35, tomorrow)
        assertEquals(p, Pending.decode(p.encode()))
        assertNull(Pending.decode("35"))
        assertNull(Pending.decode("x|2026-12-15"))
        assertNull(Pending.decode("35|not a date"))
    }
}
