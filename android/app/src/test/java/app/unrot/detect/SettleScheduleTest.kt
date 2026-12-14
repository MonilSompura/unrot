package app.unrot.detect

import app.unrot.detect.SettleSchedule.Companion.CHECK_DELAY_MS
import app.unrot.detect.SettleSchedule.Companion.MAX_WAIT_MS
import app.unrot.detect.SettleSchedule.Companion.SETTLE_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettleScheduleTest {
    /** Plays the worker's handler: a request posts (or moves) the settle; [runDue] runs it when its time comes. */
    private class Worker {
        val schedule = SettleSchedule()
        var dueAt: Long? = null
        val ran = mutableListOf<Long>()

        fun ask(now: Long, debounce: Boolean) {
            schedule.request(now, debounce)?.let { dueAt = now + it }
        }

        fun runDue(now: Long) {
            val due = dueAt ?: return
            if (now < due) return
            dueAt = null
            schedule.ran()
            ran += due
        }
    }

    @Test fun aScrollWaitsForHalfASecondOfQuiet() {
        val w = Worker()
        w.ask(0, debounce = true)
        w.ask(200, debounce = true)
        assertEquals(700L, w.dueAt)
        w.runDue(700)
        assertEquals(listOf(700L), w.ran)
        assertFalse(w.schedule.pending)
    }

    @Test fun aScreenThatNeverStopsScrollingStillSettles() {
        // A TikTok LIVE chat: a scroll event every 100 ms, for ten seconds.
        val w = Worker()
        for (t in 0L..10_000L step 100) {
            w.runDue(t)
            w.ask(t, debounce = true)
        }
        assertTrue("settles keep coming: ${w.ran}", w.ran.size >= 4)
        assertEquals("never more than the cap after it was asked for", MAX_WAIT_MS, w.ran.first())
        w.ran.zipWithNext().forEach { (a, b) -> assertTrue("$a then $b", b - a <= MAX_WAIT_MS + 100) }
    }

    @Test fun aQuickCheckLeavesAWaitingSettleAlone() {
        val w = Worker()
        w.ask(0, debounce = true)
        assertNull(w.schedule.request(100, debounce = false))
        assertEquals(SETTLE_MS, w.dueAt)
    }

    @Test fun aQuickCheckWithNothingWaitingRunsSoon() {
        val w = Worker()
        w.ask(1_000, debounce = false)
        assertEquals(1_000 + CHECK_DELAY_MS, w.dueAt)
        assertTrue(w.schedule.pending)
    }

    @Test fun theTimeUpCheckIsNotPostponedForeverByScrolling() {
        // The timer ran out mid-scroll and asked for a check; the scrolling goes on.
        val w = Worker()
        w.ask(0, debounce = false)
        var t = 100L
        while (w.ran.isEmpty() && t < 60_000) {
            w.ask(t, debounce = true)
            t += 100
            w.runDue(t)
        }
        assertTrue("ran at ${w.ran}", w.ran.single() <= MAX_WAIT_MS)
    }
}
