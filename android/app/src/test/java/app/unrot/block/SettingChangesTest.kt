package app.unrot.block

import app.unrot.block.SettingChanges.Limit
import app.unrot.block.SettingChanges.Outcome
import app.unrot.block.SettingChanges.Pending
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SettingChangesTest {
    private val zone = ZoneId.of("Asia/Kolkata") // IST, UTC+5:30
    private val min = 60_000L
    private val hour = 60 * min

    private fun at(day: Int, h: Int, m: Int = 0, z: ZoneId = zone): Long =
        LocalDateTime.of(2026, 12, day, h, m).atZone(z).toInstant().toEpochMilli()

    private val now = at(14, 18) // 18:00 on Monday 14 December, IST
    private val tomorrow = at(15, 0) // the next midnight, IST
    private val home = Limit.Minutes("com.instagram.android/home", defaultMinutes = 15)

    private fun decide(limit: Limit, current: Int, requested: Int, setup: Boolean = false) =
        SettingChanges.decide(limit, current, requested, now, zone, setup)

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

    @Test fun aTimeZoneWhereItIsAlreadyTomorrowDoesNotBringItForward() {
        // 18:00 in India: 30 → 50 waits for India's midnight, 6 hours away.
        val waiting = mapOf(Limit.Reels.key to (decide(Limit.Reels, 30, 50) as Outcome.Later).pending)
        // The phone moves to GMT+14, where it's already 15 December.
        assertEquals(LocalDate.of(2026, 12, 15), Instant.ofEpochMilli(now).atZone(ZoneId.of("Pacific/Kiritimati")).toLocalDate())
        assertTrue("not yet", SettingChanges.due(waiting, now + 5 * hour).isEmpty())
        assertEquals("at India's midnight", waiting, SettingChanges.due(waiting, tomorrow))
    }

    @Test fun tomorrowIsTheNextMidnightWhereTheChangeWasAsked() {
        val kiribati = ZoneId.of("Pacific/Kiritimati")
        val asked = SettingChanges.decide(Limit.Reels, 30, 50, now, kiribati, inSetup = false)
        assertEquals(Outcome.Later(Pending(50, at(16, 0, z = kiribati))), asked)
    }

    /** Presses − / + like the Limits screen does, keeping today's value and the waiting change. */
    private inner class Stepper(val limit: Limit, var current: Int) {
        var pending: Pending? = null

        fun press(delta: Int) {
            val target = SettingChanges.stepTarget(current, pending, delta)
            when (val o = decide(limit, current, target)) {
                is Outcome.Now -> {
                    current = o.value
                    pending = null
                }
                is Outcome.Later -> pending = o.pending
            }
        }
    }

    @Test fun stepperRaisesTomorrowAndLowersNow() {
        val reels = Stepper(Limit.Reels, current = 30)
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
        val tab = Stepper(home, current = 10)
        tab.press(-5)
        assertEquals(5, tab.current)
        tab.press(-5)
        assertEquals("Off waits for tomorrow", Pending(0, tomorrow), tab.pending)
        assertEquals(5, tab.current)
        tab.press(+5)
        assertEquals(5, tab.current)
        assertNull(tab.pending)
    }

    /** Bedtime as a limit value: on from 23:00 to 07:00 unless told otherwise. */
    private fun bed(on: Boolean = true, start: Int = 23, end: Int = 7) = BedtimeWindow(on, start, end).value

    @Test fun lessBedtimeWaitsAndMoreAppliesNow() {
        val today = bed()
        assertTrue("off", decide(Limit.Bedtime, today, bed(on = false)) is Outcome.Later)
        assertTrue("a later start", decide(Limit.Bedtime, today, bed(start = 0)) is Outcome.Later)
        assertTrue("an earlier end", decide(Limit.Bedtime, today, bed(end = 6)) is Outcome.Later)
        assertTrue("moved: an hour of it would go", decide(Limit.Bedtime, today, bed(start = 0, end = 8)) is Outcome.Later)
        assertEquals("an earlier start", Outcome.Now(bed(start = 22)), decide(Limit.Bedtime, today, bed(start = 22)))
        assertEquals("a later end", Outcome.Now(bed(end = 8)), decide(Limit.Bedtime, today, bed(end = 8)))
        assertEquals("switched on", Outcome.Now(today), decide(Limit.Bedtime, bed(on = false), today))
        assertEquals("hours moved while it's off", Outcome.Now(bed(on = false, start = 1)), decide(Limit.Bedtime, bed(on = false), bed(on = false, start = 1)))
    }

    @Test fun lessBedtimeWaitsUntilTonightsHasEnded() {
        // 18:00, bedtime 23:00 to 07:00: tonight's still runs; the change takes over at 07:00 tomorrow.
        assertEquals(Outcome.Later(Pending(bed(on = false), at(15, 7))), decide(Limit.Bedtime, bed(), bed(on = false)))
        // Asked at 23:30, in bedtime: not at midnight either.
        assertEquals(at(15, 7), SettingChanges.takesEffect(Limit.Bedtime, bed(), at(14, 23, 30), zone))
        // Asked at 03:00: this bedtime ends at 07:00, so the change waits for tomorrow, like a limit.
        assertEquals(at(15, 0), SettingChanges.takesEffect(Limit.Bedtime, bed(), at(14, 3), zone))
        // Bedtime from 01:00 to 06:00, asked in the evening: tonight's still runs.
        assertEquals(at(15, 6), SettingChanges.takesEffect(Limit.Bedtime, bed(start = 1, end = 6), at(14, 20), zone))
        // Other limits only wait for midnight.
        assertEquals(at(15, 0), SettingChanges.takesEffect(Limit.Reels, 30, at(14, 23, 30), zone))
    }

    @Test fun duringSetupEveryChangeAppliesNow() {
        assertEquals(Outcome.Now(35), decide(Limit.Reels, 30, 35, setup = true))
        assertEquals(Outcome.Now(0), decide(home, 15, 0, setup = true))
        assertEquals(Outcome.Now(0), decide(Limit.BeastMode, 1, 0, setup = true))
        assertEquals(Outcome.Now(bed(on = false)), decide(Limit.Bedtime, bed(), bed(on = false), setup = true))
    }

    @Test fun setupIsTheFirst24Hours() {
        val first = 1_000_000L
        assertTrue(SettingChanges.inSetup(first, first))
        assertTrue(SettingChanges.inSetup(first, first + SettingChanges.SETUP_MS - 1))
        assertFalse(SettingChanges.inSetup(first, first + SettingChanges.SETUP_MS))
        assertFalse("a clock behind the first launch isn't setup", SettingChanges.inSetup(first, first - 1))
    }

    @Test fun anUpdateDoesNotStartANewSetupPeriod() {
        // No first launch kept, but counts since 1 September: setup began then, and is long over.
        val first = SettingChanges.firstLaunch(LocalDate.of(2026, 9, 1), now, zone)
        assertEquals(LocalDate.of(2026, 9, 1).atStartOfDay(zone).toInstant().toEpochMilli(), first)
        assertFalse(SettingChanges.inSetup(first, now))
        assertEquals("a new install starts now", now, SettingChanges.firstLaunch(null, now, zone))
        assertEquals("never later than now", now, SettingChanges.firstLaunch(LocalDate.of(2026, 12, 20), now, zone))
    }

    @Test fun valuesStayInRange() {
        assertEquals(Outcome.Now(Budget.MIN_BUDGET), decide(Limit.Reels, Budget.MIN_BUDGET, 0))
        assertEquals(Outcome.Now(Budget.MAX_BUDGET), decide(Limit.Reels, Budget.MAX_BUDGET, Budget.MAX_BUDGET + 5))
        assertEquals(Outcome.Later(Pending(Budget.MAX_TIME_MINUTES, tomorrow)), decide(home, 175, 500))
        assertEquals(bed(start = 1), SettingChanges.clamp(Limit.Bedtime, BedtimeWindow(true, 25, 7).value))
    }

    @Test fun looserMeans() {
        assertTrue(SettingChanges.loosens(Limit.Reels, 30, 31))
        assertFalse(SettingChanges.loosens(Limit.Reels, 31, 30))
        assertTrue("0 minutes is no limit", SettingChanges.loosens(home, 180, 0))
        assertFalse(SettingChanges.loosens(home, 0, 180))
        assertTrue(SettingChanges.loosens(Limit.Blocking, 1, 0))
        assertFalse(SettingChanges.loosens(Limit.Blocking, 0, 0))
        assertTrue(SettingChanges.loosens(Limit.Bedtime, bed(), bed(on = false)))
        assertFalse(SettingChanges.loosens(Limit.Bedtime, bed(on = false), bed()))
    }

    @Test fun waitingChangesApplyAtTheirMoment() {
        val pending = mapOf(Limit.Reels.key to Pending(35, tomorrow), home.key to Pending(0, now))
        assertEquals(setOf(home.key), SettingChanges.due(pending, now).keys)
        assertEquals(setOf(home.key), SettingChanges.due(pending, tomorrow - 1).keys)
        assertEquals(pending, SettingChanges.due(pending, tomorrow))
        assertEquals("later still applies them", pending, SettingChanges.due(pending, tomorrow + 72 * hour))
        assertTrue(SettingChanges.due(pending, now - 1).isEmpty())
    }

    @Test fun notes() {
        assertEquals("Changes to 45 tomorrow", SettingChanges.note(Limit.Reels, 45))
        assertEquals("Changes to 20 min tomorrow", SettingChanges.note(home, 20))
        assertEquals("Turns off tomorrow", SettingChanges.note(home, 0))
        assertEquals("Turns off tomorrow", SettingChanges.note(Limit.Blocking, 0))
        assertEquals("Turns off tomorrow", SettingChanges.note(Limit.BeastMode, 0))
        assertEquals("Turns off tomorrow", SettingChanges.note(Limit.Bedtime, bed(on = false)))
        assertEquals("Changes to 00:00–07:00 tomorrow", SettingChanges.note(Limit.Bedtime, bed(start = 0)))
    }

    @Test fun keysAreStableAndDistinct() {
        assertEquals("minutes|com.instagram.android/home", home.key)
        assertEquals("bedtime", Limit.Bedtime.key)
        val keys = listOf(Limit.Reels, home, Limit.Minutes("x/explore", 10), Limit.Blocking, Limit.BeastMode, Limit.Bedtime).map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun pendingRoundTrip() {
        val p = Pending(35, tomorrow)
        assertEquals(p, Pending.decode(p.encode(), zone))
        assertNull(Pending.decode("35", zone))
        assertNull(Pending.decode("x|2026-12-15", zone))
        assertNull(Pending.decode("35|not a date", zone))
    }

    @Test fun aChangeSavedAsADayBecomesThatDaysStart() {
        // What older versions saved: the day it applies from.
        assertEquals(Pending(35, tomorrow), Pending.decode("35|2026-12-15", zone))
    }
}
