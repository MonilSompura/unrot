package app.unrot.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThrottleTest {
    private val throttle = Throttle(intervalMs = 30_000)

    private fun runAt(now: Long) {
        throttle.request(now)
        throttle.ran(now)
    }

    @Test fun firstRequestRunsNow() {
        assertEquals(0L, throttle.request(now = 1_000))
    }

    @Test fun secondsWaitUntil30sAfterTheLastRun() {
        runAt(0)
        assertEquals(20_000L, throttle.request(10_000))
    }

    @Test fun requestsWhileWaitingFoldIntoTheScheduledRun() {
        runAt(0)
        assertEquals(20_000L, throttle.request(10_000))
        assertNull(throttle.request(15_000))
        assertNull(throttle.request(29_999))
    }

    @Test fun aReelRunsNowEvenWhileSecondsWait() {
        runAt(0)
        throttle.request(10_000) // seconds: scheduled for 30 000
        assertEquals(0L, throttle.request(12_000, urgent = true))
        throttle.ran(12_000)
        assertEquals(29_000L, throttle.request(13_000)) // 30 s after the reel's redraw
    }

    @Test fun afterAQuietSpellSecondsRunNow() {
        runAt(0)
        assertEquals(0L, throttle.request(45_000))
    }

    @Test fun aReelWhenARunIsAlreadyDueAddsNothing() {
        assertEquals(0L, throttle.request(5_000))
        assertNull(throttle.request(5_000, urgent = true))
    }
}
