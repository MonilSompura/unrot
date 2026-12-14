package app.unrot.block

import app.unrot.block.OffTime.Exit
import app.unrot.block.OffTime.Mark
import app.unrot.block.OffTime.Period
import app.unrot.block.OffTime.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class OffTimeTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val t0 = Instant.parse("2026-12-14T09:00:00Z").toEpochMilli()
    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour

    /** The process that left the heartbeat, and the one that's running now. */
    private val pid = 4242
    private val newPid = 5151

    /** A mark [after] ms past t0 in the same boot (clocks agree; the phone stayed awake), by the old process. */
    private fun mark(after: Long, boot: Int = 7, elapsedAtT0: Long = hour, awake: Long = after, pid: Int = this.pid) =
        Mark(ms = t0 + after, wallMs = t0 + after, elapsedMs = elapsedAtT0 + after, uptimeMs = elapsedAtT0 + awake, boot = boot, pid = pid)

    /** The reading when the detector is back, in a new process. */
    private fun now(after: Long, awake: Long = after) = mark(after, awake = awake, pid = newPid)

    /** A reading [after] t0 in the next boot, which started [upFor] ago. */
    private fun afterReboot(after: Long, upFor: Long) =
        Mark(ms = t0 + after, wallMs = t0 + after, elapsedMs = upFor, uptimeMs = upFor, boot = 8, pid = newPid)

    @Test fun firstStartHasNoGap() {
        assertNull(OffTime.period(now(0), offSince = null, heartbeat = null, exits = emptyList()))
    }

    @Test fun turnedOffInSettings() {
        val period = OffTime.period(now(2 * hour), offSince = mark(0), heartbeat = mark(-min), exits = emptyList())
        assertEquals(Period(t0, t0 + 2 * hour, Reason.SETTINGS), period)
    }

    @Test fun forceStopCountsFromTheExit() {
        val heartbeat = mark(0)
        val exits = listOf(Exit(newPid + 1, t0 + 3 * hour, userRequested = false), Exit(pid, t0 + 30_000, userRequested = true))
        val period = OffTime.period(now(4 * hour), offSince = null, heartbeat = heartbeat, exits = exits)
        assertEquals(Period(t0 + 30_000, t0 + 4 * hour, Reason.FORCE_STOP), period)
    }

    @Test fun exitsOfOtherProcessesAreIgnored() {
        val exits = listOf(Exit(pid + 1, t0 + 20_000, userRequested = true))
        // No record of this death: only time the phone was awake since the heartbeat counts.
        val period = OffTime.period(now(10 * min), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0, t0 + 10 * min, Reason.OTHER), period)
    }

    @Test fun killedByThePhone() {
        val exits = listOf(Exit(pid, t0 + 20_000, userRequested = false))
        val period = OffTime.period(now(30 * min), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0 + 20_000, t0 + 30 * min, Reason.OTHER), period)
    }

    @Test fun clockMovedForwardBeforeAForceStopStillCounts() {
        // Heartbeat at t0; the clock is set a day ahead and Unrot force-stopped 30 s later.
        val exits = listOf(Exit(pid, t0 + day + 30_000, userRequested = true))
        // Back an hour later (the trusted clock ignored the jump; the wall clock didn't).
        val back = now(hour).copy(wallMs = t0 + day + hour)
        val period = OffTime.period(back, offSince = null, heartbeat = mark(0), exits = exits)
        // It died within one heartbeat of awake time after the last one.
        assertEquals(Period(t0 + OffTime.HEARTBEAT_MS, t0 + hour, Reason.FORCE_STOP), period)
    }

    @Test fun clockMovedBackBeforeAForceStopStillCounts() {
        val exits = listOf(Exit(pid, t0 - day + 30_000, userRequested = true))
        val period = OffTime.period(now(hour), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0, t0 + hour, Reason.FORCE_STOP), period)
    }

    @Test fun anExitWithThisProcesssPidIsAnOldOne() {
        // Same boot, same pid: the process that left the heartbeat is still running.
        val exits = listOf(Exit(pid, t0 + 20_000, userRequested = true))
        val period = OffTime.period(mark(10 * min), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0, t0 + 10 * min, Reason.OTHER), period)
    }

    @Test fun aHeartbeatWithoutAPidMatchesNoExit() {
        val exits = listOf(Exit(OffTime.NO_PID, t0 + 20_000, userRequested = true))
        val period = OffTime.period(now(10 * min), offSince = null, heartbeat = mark(0, pid = OffTime.NO_PID), exits = exits)
        assertEquals(Period(t0, t0 + 10 * min, Reason.OTHER), period)
    }

    @Test fun deepSleepIsNotAGap() {
        // Last heartbeat at night, phone asleep for 8 hours, then Unrot died with no record and came back.
        val now = now(8 * hour + 2 * min, awake = 2 * min)
        assertEquals(Period(now.ms - 2 * min, now.ms, Reason.OTHER), OffTime.period(now, null, mark(0), emptyList()))
    }

    @Test fun restartOfThePhoneIsNotAGap() {
        val back = afterReboot(9 * hour, upFor = 2 * min)
        assertNull(OffTime.period(back, offSince = null, heartbeat = mark(0), exits = emptyList()))
        assertNull(OffTime.period(back, null, mark(0), listOf(Exit(pid, t0 + 20_000, userRequested = false))))
    }

    @Test fun offAcrossARestartCountsFromWhenItWentOff() {
        val period = OffTime.period(afterReboot(9 * hour, upFor = 2 * hour), offSince = mark(0), heartbeat = mark(-min), exits = emptyList())
        assertEquals(Period(t0, t0 + 9 * hour, Reason.SETTINGS), period)
    }

    @Test fun offInSettingsThenARestartKeepsTheTimeBeforeIt() {
        // Off in Settings for 2 h, the phone restarts (off for a minute), Unrot is switched on a minute after the boot.
        val back = afterReboot(2 * hour + 2 * min, upFor = min)
        val period = OffTime.period(back, offSince = mark(0), heartbeat = mark(-min), exits = emptyList())!!
        assertEquals(Period(t0, back.ms, Reason.SETTINGS), period)
        assertTrue(period.seconds >= 2 * 3600)
    }

    @Test fun forceStopAcrossARestartCountsFromTheStop() {
        val exits = listOf(Exit(pid, t0 + 30_000, userRequested = true))
        val period = OffTime.period(afterReboot(9 * hour, upFor = 2 * hour), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0 + 30_000, t0 + 9 * hour, Reason.FORCE_STOP), period)
    }

    @Test fun forceStopAcrossARestartHappenedBeforeTheBoot() {
        // The wall clock said a day later (it had been moved): the process still died before the boot.
        val exits = listOf(Exit(pid, t0 + day, userRequested = true))
        val period = OffTime.period(afterReboot(9 * hour, upFor = 2 * hour), offSince = null, heartbeat = mark(0), exits = exits)
        assertEquals(Period(t0 + 7 * hour, t0 + 9 * hour, Reason.FORCE_STOP), period)
    }

    @Test fun veryLongGapsAreCut() {
        val days = OffTime.MAX_DAYS + 10
        val now = now(days * 24 * hour)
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
        val m = Mark(1L, 2L, 3L, 4L, 5, 6)
        assertEquals(m, Mark.decode(m.encode()))
        assertEquals("saved before pids were kept", Mark(1L, 2L, 3L, 4L, 5, OffTime.NO_PID), Mark.decode("1,2,3,4,5"))
        assertNull(Mark.decode("1,2,3"))
        assertNull(Mark.decode("1,x,3,4,5,6"))
    }
}
