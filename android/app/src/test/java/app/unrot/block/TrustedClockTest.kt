package app.unrot.block

import app.unrot.block.TrustedClock.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TrustedClockTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val start = Instant.parse("2026-12-14T09:00:00Z").toEpochMilli() // 10:00 in Berlin
    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour

    /** A phone: its wall clock can be set, elapsedRealtime can't. Each read keeps the state, like the app. */
    private inner class Phone(var wall: Long = start, var elapsed: Long = 5 * min, var boot: Int = 7) {
        var state: State? = null

        fun pass(ms: Long) {
            wall += ms
            elapsed += ms
        }

        fun read(): Long = TrustedClock.read(wall, elapsed, boot, state).also { state = it.state }.ms

        fun reboot(offFor: Long) {
            wall += offFor
            elapsed = 20_000L
            boot++
        }

        fun date(): LocalDate = Instant.ofEpochMilli(read()).atZone(zone).toLocalDate()
    }

    @Test fun normalFlowFollowsTheWallClock() {
        val phone = Phone()
        assertEquals(start, phone.read())
        phone.pass(3 * hour)
        assertEquals(start + 3 * hour, phone.read())
    }

    @Test fun smallCorrectionsAreFollowed() {
        val phone = Phone()
        phone.read()
        phone.pass(hour)
        phone.wall += 2 * min // network time nudges the clock
        assertEquals(start + hour + 2 * min, phone.read())
    }

    @Test fun clockMovedForwardGivesNoFreshDay() {
        val phone = Phone()
        val today = phone.date()
        phone.pass(min)
        phone.wall += day
        assertEquals(start + min, phone.read())
        assertEquals(today, phone.date())
        phone.pass(30 * min)
        assertEquals("keeps ignoring the jump", start + 31 * min, phone.read())
    }

    @Test fun clockMovedForwardGivesNoNewWeeklyBreak() {
        val phone = Phone()
        val week = Budget.isoWeek(phone.date())
        phone.wall += 7 * day
        assertEquals(week, Budget.isoWeek(phone.date()))
        assertFalse(Budget.breakAvailable(false, week, Budget.isoWeek(phone.date())))
    }

    @Test fun clockMovedBackIsIgnored() {
        val phone = Phone()
        phone.read()
        phone.pass(10 * min)
        phone.wall -= 3 * hour
        assertEquals(start + 10 * min, phone.read())
    }

    @Test fun neverGoesBackwardsWithinABoot() {
        val phone = Phone()
        phone.read()
        phone.pass(10 * min)
        val before = phone.read()
        phone.wall -= 4 * min // inside the window, but behind the last reading
        assertEquals(before, phone.read())
    }

    @Test fun smallStepsCantAddUp() {
        val phone = Phone()
        phone.read()
        repeat(6) {
            phone.pass(min)
            phone.wall -= 4 * min
            phone.read()
        }
        // 6 real minutes passed; the clock was wound back 24 minutes in steps of 4
        assertEquals(start + 6 * min, phone.read())
    }

    @Test fun clockFixedAfterAJumpIsFollowedAgain() {
        val phone = Phone()
        phone.read()
        phone.wall += day
        phone.read()
        phone.wall -= day // the user sets it right again
        phone.pass(20 * min)
        assertEquals(start + 20 * min, phone.read())
    }

    @Test fun restartingTheAppInTheSameBootKeepsIgnoringAJump() {
        val phone = Phone()
        phone.read()
        phone.wall += day
        phone.pass(min)
        phone.read()
        val saved = State.decode(phone.state!!.encode()) // what a new process loads from prefs
        phone.pass(min)
        assertEquals(start + 2 * min, TrustedClock.read(phone.wall, phone.elapsed, phone.boot, saved).ms)
    }

    @Test fun rebootAfterTheClockWasSetBackNeverGoesBackwards() {
        val phone = Phone()
        phone.read()
        phone.pass(hour)
        val last = phone.read()
        phone.wall -= 2 * day
        phone.reboot(offFor = 5 * min)
        assertEquals(last, phone.read())
        phone.pass(10 * min)
        assertEquals(last + 10 * min, phone.read())
    }

    @Test fun rebootAfterThePhoneWasOffTakesTheWallClock() {
        val phone = Phone()
        phone.read()
        phone.reboot(offFor = 8 * hour)
        assertEquals(start + 8 * hour, phone.read())
    }

    @Test fun rebootIsSeenWithoutABootCount() {
        val phone = Phone(boot = TrustedClock.UNKNOWN_BOOT)
        phone.read()
        phone.pass(hour)
        val last = phone.read()
        phone.wall -= day
        phone.elapsed = 10_000L // elapsedRealtime restarted
        assertEquals(last, phone.read())
    }

    @Test fun knownGapClockForwardThenRebootIsAccepted() {
        val phone = Phone()
        phone.read()
        phone.wall += day
        phone.reboot(offFor = min)
        assertEquals(start + day + min, phone.read())
    }

    @Test fun breakEndsOnTimeWhenTheClockIsSetBack() {
        val phone = Phone()
        val breakUntil = phone.read() + Budget.BREAK_MINUTES * min
        phone.pass(min)
        phone.wall -= hour // try to stretch the break
        assertFalse(Budget.shouldBlock(30, 30, true, phone.read(), breakUntil))
        phone.pass(4 * min)
        assertTrue("the 5 minutes are up", Budget.shouldBlock(30, 30, true, phone.read(), breakUntil))
    }

    @Test fun stateRoundTrip() {
        val s = State(boot = 3, baseMs = 123L, lastMs = 456L, lastElapsedMs = 789L)
        assertEquals(s, State.decode(s.encode()))
        assertNull(State.decode("garbage"))
        assertNull(State.decode("1,2,3"))
    }

    @Test fun startOfNextDayIsTheNextLocalMidnight() {
        fun berlin(text: String) = java.time.LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        assertEquals(berlin("2026-12-15T00:00"), TrustedClock.startOfNextDay(start, zone))
        assertEquals("at midnight: the one after", berlin("2026-12-16T00:00"), TrustedClock.startOfNextDay(berlin("2026-12-15T00:00"), zone))
        // The day the clocks go forward has 23 hours.
        assertEquals(23 * hour, TrustedClock.startOfNextDay(berlin("2027-03-28T12:00"), zone) - berlin("2027-03-28T00:00"))
        assertEquals("same instant, another zone", Instant.parse("2026-12-14T10:00:00Z").toEpochMilli(), TrustedClock.startOfNextDay(start, ZoneId.of("Pacific/Kiritimati")))
    }
}
