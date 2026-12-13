package app.unrot.block

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SessionPolicyTest {
    private val min = 60_000L
    private fun at(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test fun newSessionWhenFirstTodayOrThreeMinutesAway() {
        assertTrue("first today", SessionPolicy.isNewSession(null, 10 * min, sameDay = true))
        assertFalse(SessionPolicy.isNewSession(0, 3 * min - 1, sameDay = true))
        assertTrue(SessionPolicy.isNewSession(0, 3 * min, sameDay = true))
        assertTrue("last seen yesterday", SessionPolicy.isNewSession(0, 1000, sameDay = false))
        assertTrue("clock went backwards", SessionPolicy.isNewSession(5 * min, 1 * min, sameDay = true))
    }

    @Test fun pausesOnlyNewSessionsThatAreNotBlocked() {
        assertTrue(SessionPolicy.shouldPause(pauseOn = true, newSession = true, blocked = false))
        assertFalse("switched off", SessionPolicy.shouldPause(pauseOn = false, newSession = true, blocked = false))
        assertFalse("same session", SessionPolicy.shouldPause(pauseOn = true, newSession = false, blocked = false))
        assertFalse("the block shows instead", SessionPolicy.shouldPause(pauseOn = true, newSession = true, blocked = true))
    }

    @Test fun pauseGrowsTwoSecondsForEachOpenAfterTheThirdUpToFifteen() {
        assertEquals(listOf(5, 5, 5, 7, 9, 11, 13, 15, 15), (1..9).map(SessionPolicy::pauseSeconds))
        assertEquals(5, SessionPolicy.pauseSeconds(0))
        assertEquals(15, SessionPolicy.pauseSeconds(100))
    }

    @Test fun cueEveryNReels() {
        assertFalse(SessionPolicy.cueDue(19, 20))
        assertTrue(SessionPolicy.cueDue(20, 20))
        assertFalse(SessionPolicy.cueDue(21, 20))
        assertTrue(SessionPolicy.cueDue(40, 20))
        assertTrue(SessionPolicy.cueDue(10, 10))
        assertFalse(SessionPolicy.cueDue(20, 30))
        assertTrue(SessionPolicy.cueDue(30, 30))
        assertFalse("off", SessionPolicy.cueDue(20, 0))
        assertFalse(SessionPolicy.cueDue(0, 20))
    }

    @Test fun cueSettingStepsThroughOffTenTwentyThirty() {
        assertEquals(30, SessionPolicy.stepCue(20, up = true))
        assertEquals(30, SessionPolicy.stepCue(30, up = true))
        assertEquals(10, SessionPolicy.stepCue(20, up = false))
        assertEquals(0, SessionPolicy.stepCue(10, up = false))
        assertEquals(0, SessionPolicy.stepCue(0, up = false))
        assertEquals(10, SessionPolicy.stepCue(0, up = true))
        assertEquals("unknown value falls back to the default", 20, SessionPolicy.validCue(7))
    }

    @Test fun bedtimeAcrossMidnight() {
        assertFalse(SessionPolicy.inBedtime(at(22, 59), 23, 7))
        assertTrue(SessionPolicy.inBedtime(at(23), 23, 7))
        assertTrue(SessionPolicy.inBedtime(at(0), 23, 7))
        assertTrue(SessionPolicy.inBedtime(at(3, 30), 23, 7))
        assertTrue(SessionPolicy.inBedtime(at(6, 59), 23, 7))
        assertFalse(SessionPolicy.inBedtime(at(7), 23, 7))
        assertFalse(SessionPolicy.inBedtime(at(12), 23, 7))
    }

    @Test fun bedtimeWithinOneDay() {
        assertFalse(SessionPolicy.inBedtime(at(0, 59), 1, 6))
        assertTrue(SessionPolicy.inBedtime(at(1), 1, 6))
        assertTrue(SessionPolicy.inBedtime(at(5, 59), 1, 6))
        assertFalse(SessionPolicy.inBedtime(at(6), 1, 6))
        assertFalse("the same hour twice is no bedtime", SessionPolicy.inBedtime(at(5), 5, 5))
    }

    @Test fun bedtimeBlocksUnlessOffOrOnABreak() {
        assertTrue(SessionPolicy.bedtimeBlocks(true, at(1), 23, 7, nowMillis = 10, breakUntilMillis = 0))
        assertFalse(SessionPolicy.bedtimeBlocks(false, at(1), 23, 7, nowMillis = 10, breakUntilMillis = 0))
        assertFalse("emergency break", SessionPolicy.bedtimeBlocks(true, at(1), 23, 7, nowMillis = 10, breakUntilMillis = 20))
        assertTrue("break over", SessionPolicy.bedtimeBlocks(true, at(1), 23, 7, nowMillis = 20, breakUntilMillis = 20))
        assertFalse(SessionPolicy.bedtimeBlocks(true, at(12), 23, 7, nowMillis = 10, breakUntilMillis = 0))
    }

    @Test fun beastModeLocksBedtimeOnlyWhileItIsOn() {
        assertTrue(SessionPolicy.bedtimeLocked(beastMode = true, enabled = true, at(1), 23, 7))
        assertFalse(SessionPolicy.bedtimeLocked(beastMode = false, enabled = true, at(1), 23, 7))
        assertFalse(SessionPolicy.bedtimeLocked(beastMode = true, enabled = true, at(12), 23, 7))
        assertFalse(SessionPolicy.bedtimeLocked(beastMode = true, enabled = false, at(1), 23, 7))
    }

    @Test fun bedtimeHoursWrapAroundAndNeverMeet() {
        assertEquals(0, SessionPolicy.stepHour(23, 1, other = 7))
        assertEquals(23, SessionPolicy.stepHour(0, -1, other = 7))
        assertEquals("skips the other end", 8, SessionPolicy.stepHour(6, 1, other = 7))
        assertEquals(6, SessionPolicy.stepHour(8, -1, other = 7))
    }

    @Test fun promptDefaultsAndCleanup() {
        assertEquals("What are you here for?", SessionPolicy.prompt(""))
        assertEquals("What are you here for?", SessionPolicy.prompt("  \n "))
        assertEquals("Is this why you picked up the phone?", SessionPolicy.prompt("  Is this why you\npicked up   the phone? "))
        assertEquals(SessionPolicy.MAX_PROMPT_LENGTH, SessionPolicy.cleanPrompt("x".repeat(200)).length)
    }
}
