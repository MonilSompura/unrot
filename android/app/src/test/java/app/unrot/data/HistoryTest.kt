package app.unrot.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HistoryTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val ig = "com.instagram.android"
    private val yt = "com.google.android.youtube"

    @Test fun lastSevenDaysOldestFirstEndingToday() {
        val days = History.lastDays(emptyMap<String, Any>(), today, 7)
        assertEquals((6 downTo 0).map { today.minusDays(it.toLong()) }, days.map { it.date })
    }

    @Test fun reelsAddUpAcrossAppsAndSecondsStayPerSurface() {
        val all = mapOf(
            "count|2026-12-13|$ig" to 12,
            "count|2026-12-13|$yt" to 11,
            "secs|2026-12-13|$ig/home" to 300,
            "secs|2026-12-13|$ig/explore" to 95,
            "count|2026-12-14|$ig" to 4,
        )
        val days = History.lastDays(all, today, 7)
        assertEquals(23, days[5].reels)
        assertEquals(300, days[5].secondsOn("$ig/home"))
        assertEquals(95, days[5].secondsOn("$ig/explore"))
        assertEquals(4, days[6].reels)
        assertEquals(0, days[6].secondsOn("$ig/home"))
    }

    @Test fun quietDaysAfterCountingStartedAreZeroAndEarlierDaysHaveNoData() {
        val days = History.lastDays(mapOf("count|2026-12-09|$ig" to 5), today, 7)
        assertEquals(listOf(false, true, true, true, true, true, true), days.map { it.tracked })
        assertEquals(listOf(0, 5, 0, 0, 0, 0, 0), days.map { it.reels })
    }

    @Test fun todayIsTrackedEvenOnTheFirstMorning() {
        val days = History.lastDays(emptyMap<String, Any>(), today, 3)
        assertEquals(listOf(false, false, true), days.map { it.tracked })
    }

    @Test fun keysOlderThanTheWindowStillMarkWhenCountingStarted() {
        val days = History.lastDays(mapOf("count|2026-11-01|$ig" to 3), today, 7)
        assertTrue(days.all { it.tracked && it.reels == 0 })
    }

    @Test fun ignoresSettingsAndMalformedKeys() {
        val all = mapOf(
            "budget" to 30,
            "limit|$ig/home" to 15,
            "breakUntil" to 0L,
            "count|not-a-date|$ig" to 99,
            "count|2026-12-13" to 7,
            "count|2026-12-12|$ig" to "12",
        )
        val days = History.lastDays(all, today, 7)
        assertTrue(days.all { it.reels == 0 && it.seconds.isEmpty() })
        assertEquals(listOf(false, false, false, false, false, false, true), days.map { it.tracked })
    }

    @Test fun windowCrossesTheNewYear() {
        val all = mapOf("count|2026-12-31|$ig" to 8, "count|2027-01-01|$ig" to 3)
        val days = History.lastDays(all, LocalDate.of(2027, 1, 2), 7)
        assertEquals(LocalDate.of(2026, 12, 27), days.first().date)
        assertEquals(listOf(0, 0, 0, 0, 8, 3, 0), days.map { it.reels })
    }

    @Test fun firstCountedDay() {
        val all = mapOf(
            "count|2026-12-13|$ig" to 4,
            "secs|2026-09-02|$ig/home" to 300,
            "count|not-a-date|$ig" to 1,
            "opens|2026-01-01|$ig" to 2,
            "budget" to 30,
        )
        assertEquals(LocalDate.of(2026, 9, 2), History.firstDay(all))
        assertEquals(null, History.firstDay(mapOf("budget" to 30)))
    }
}
