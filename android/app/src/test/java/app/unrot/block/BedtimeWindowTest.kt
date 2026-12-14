package app.unrot.block

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class BedtimeWindowTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun oneValueRoundTrip() {
        val w = BedtimeWindow(on = true, start = 23, end = 7)
        assertEquals(1_23_07, w.value)
        assertEquals(w, BedtimeWindow.of(w.value))
        assertEquals("off keeps its hours", BedtimeWindow(false, 23, 7), BedtimeWindow.of(23_07))
        assertEquals(BedtimeWindow(true, 0, 6), BedtimeWindow.of(1_00_06))
    }

    @Test fun hoursItCovers() {
        assertEquals(setOf(23, 0, 1, 2, 3, 4, 5, 6), BedtimeWindow(true, 23, 7).hours)
        assertEquals(setOf(1, 2, 3, 4, 5), BedtimeWindow(true, 1, 6).hours)
        assertTrue("off", BedtimeWindow(false, 23, 7).hours.isEmpty())
        assertTrue("the same hour twice is no bedtime", BedtimeWindow(true, 5, 5).hours.isEmpty())
    }

    @Test fun whenTheCurrentOrNextBedtimeEnds() {
        val w = BedtimeWindow(true, 23, 7)
        assertEquals("before tonight's", at(15, 7), w.nextEnd(at(14, 12), zone))
        assertEquals("in it, before midnight", at(15, 7), w.nextEnd(at(14, 23, 30), zone))
        assertEquals("in it, after midnight", at(14, 7), w.nextEnd(at(14, 3), zone))
        assertEquals("just over: the next one", at(15, 7), w.nextEnd(at(14, 7), zone))
        assertEquals("after midnight only", at(15, 6), BedtimeWindow(true, 1, 6).nextEnd(at(14, 22), zone))
        assertNull(BedtimeWindow(false, 23, 7).nextEnd(at(14, 12), zone))
    }
}
