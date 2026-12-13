package app.unrot.block

import app.unrot.block.OffTime.Exit
import app.unrot.block.OffTime.Mark
import app.unrot.block.OffTime.Period
import app.unrot.block.OffTime.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class OffTimeTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val t0 = Instant.parse("2026-12-14T09:00:00Z").toEpochMilli()
    private val min = 60_000L
    private val hour = 60 * min

    /** A mark [after] ms past t0 in the same boot (clocks agree; the phone stayed awake). */
    private fun mark(after: Long, boot: Int = 7, elapsedAtT0: Long = hour, awake: Long = after) =
        Mark(ms = t0 + after, wallMs = t0 + after, elapsedMs = elapsedAtT0 + after, uptimeMs = elapsedAtT0 + awake, boot = boot)

    @Test fun firstStartHasNoGap() {
        assertNull(OffTime.period(mark(0), offSince = null, heartbeat = null, exits = emptyList()))
    }

    @Test fun turnedOffInSettings() {
        val period = OffTime.period(mark(2 * hour), offSince = mark(0), heartbeat = mark(-min), exits = emptyList())
        assertEquals(Period(t0, t0 + 2 * hour, Reason.SETTINGS), period)
    }

    @Test fun forceStopCountsFromTheExit() {
        val heartbeat = mark(0)
        val exits = listOf(Exit(t0 + 3 * hour, userRequested = false), Exit(t0 + 30_000, userRequested = true))
        val period = OffTime.period(mark(4 * hour), offSince = null, heartbeat = heartbeat, exits = exits)
        assertEquals(Period(t0 + 30_000, t0 + 4 * hour, Reason.FORCE_STOP), period)
    }

    @Test fun exitsBeforeTheLastHeartbeatAreOld() {
        val exits = listOf(Exit(t0 - hour, userRequested = true))
        // No record of this death: only time the phone was awake since the heartbeat counts.
        val period = OffTime.period(mark(10 * min), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0, t0 + 10 * min, Reason.OTHER), period)
    }

    @Test fun killedByThePhone() {
        val exits = listOf(Exit(t0 + 20_000, userRequested = false))
        val period = OffTime.period(mark(30 * min), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0 + 20_000, t0 + 30 * min, Reason.OTHER), period)
    }

    @Test fun deepSleepIsNotAGap() {
        // Last heartbeat at night, phone asleep for 8 hours, then Unrot died with no record and came back.
        val now = mark(8 * hour + 2 * min, awake = 2 * min)
        assertEquals(Period(now.ms - 2 * min, now.ms, Reason.OTHER), OffTime.period(now, null, mark(0), emptyList()))
    }

    @Test fun restartOfThePhoneIsNotAGap() {
        val afterReboot = Mark(ms = t0 + 9 * hour, wallMs = t0 + 9 * hour, elapsedMs = 2 * min, uptimeMs = 2 * min, boot = 8)
        assertNull(OffTime.period(afterReboot, offSince = null, heartbeat = mark(0), exits = emptyList()))
        assertNull(OffTime.period(afterReboot, null, mark(0), listOf(Exit(t0 + 20_000, userRequested = false))))
    }

    @Test fun offAcrossARestartCountsFromTheBoot() {
        val afterReboot = Mark(ms = t0 + 9 * hour, wallMs = t0 + 9 * hour, elapsedMs = 2 * hour, uptimeMs = 2 * hour, boot = 8)
        val period = OffTime.period(afterReboot, offSince = mark(0), heartbeat = mark(-min), exits = emptyList())
        assertEquals(Period(t0 + 7 * hour, t0 + 9 * hour, Reason.SETTINGS), period)
    }

    @Test fun veryLongGapsAreCut() {
        val days = OffTime.MAX_DAYS + 10
        val now = mark(days * 24 * hour)
        val period = OffTime.period(now, offSince = mark(0), heartbeat = null, exits = emptyList())!!
        assertEquals(OffTime.MAX_DAYS * 24 * hour, period.toMs - period.fromMs)
    }

    @Test fun splitsAcrossMidnight() {
        val from = Instant.parse("2026-12-14T22:30:00Z").toEpochMilli() // 23:30 in Berlin
        val days = OffTime.secondsByDay(from, from + 90 * min, zone)
        assertEquals(mapOf(LocalDate.of(2026, 12, 14) to 30 * 60, LocalDate.of(2026, 12, 15) to 60 * 60), days)
    }

    @Test fun mainReasonIsTheOneWithMostTime() {
        assertEquals(Reason.SETTINGS, OffTime.mainReason(mapOf(Reason.SETTINGS to 7200, Reason.FORCE_STOP to 3)))
        assertNull(OffTime.mainReason(emptyMap()))
    }

    @Test fun bannerText() {
        assertEquals("Unrot was off for 2 h 10 min today (turned off in Settings)", OffTime.banner(7800, Reason.SETTINGS))
        assertEquals("Unrot was off for 12 min today (force-stopped)", OffTime.banner(12 * 60 + 40, Reason.FORCE_STOP))
        assertEquals("Unrot was off for 3 h today (stopped by the phone)", OffTime.banner(3 * 3600, Reason.OTHER))
        assertEquals("Unrot was off for 1 min today", OffTime.banner(61, null))
    }

    @Test fun markRoundTrip() {
        val m = Mark(1L, 2L, 3L, 4L, 5)
        assertEquals(m, Mark.decode(m.encode()))
        assertNull(Mark.decode("1,2,3"))
    }
}
