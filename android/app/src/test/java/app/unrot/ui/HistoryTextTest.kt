package app.unrot.ui

import app.unrot.data.DayUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class HistoryTextTest {
    private val today = LocalDate.of(2026, 12, 14) // a Monday

    /** Reels per day, oldest first, ending today; null is a day before Unrot started counting. */
    private fun days(vararg reels: Int?): List<DayUsage> = reels.mapIndexed { i, n ->
        DayUsage(today.minusDays((reels.size - 1 - i).toLong()), n ?: 0, tracked = n != null)
    }

    @Test fun yesterdayAgainstTheDayBefore() {
        assertEquals("Yesterday 23 reels · −30% vs the day before", HistoryText.yesterday(days(33, 23, 5)))
        assertEquals("Yesterday 23 reels · +15% vs the day before", HistoryText.yesterday(days(20, 23, 5)))
    }

    @Test fun sameZeroAndRounding() {
        assertEquals("Yesterday 7 reels · same as the day before", HistoryText.yesterday(days(7, 7, 0)))
        assertEquals("Yesterday 4 reels · up from 0 the day before", HistoryText.yesterday(days(0, 4, 0)))
        assertEquals("Yesterday 0 reels · −100% vs the day before", HistoryText.yesterday(days(10, 0, 0)))
        assertEquals("about the same as the day before", HistoryText.change(401, 400))
    }

    @Test fun oneReel() {
        assertEquals("Yesterday 1 reel", HistoryText.yesterday(days(null, 1, 0)))
    }

    @Test fun noDayBeforeOrNoYesterday() {
        assertEquals("Yesterday 23 reels", HistoryText.yesterday(days(null, 23, 5)))
        assertEquals("Counting started today", HistoryText.yesterday(days(null, null, 5)))
        assertNull(HistoryText.yesterday(days(5)))
    }

    @Test fun chartDescriptionListsEveryDay() {
        assertEquals(
            "Reels in the last 7 days: Tuesday no data, Wednesday 12, Thursday 30, Friday 18, Saturday 45, " +
                "Sunday 23, today 9. Budget 30 a day.",
            HistoryText.chartDescription(days(null, 12, 30, 18, 45, 23, 9), budget = 30, Locale.ENGLISH),
        )
    }

    @Test fun minutesRowReadsWholeMinutes() {
        val surface = "com.instagram.android/home"
        val week = days(3, 4).mapIndexed { i, d -> d.copy(seconds = mapOf(surface to listOf(185, 259)[i])) }
        assertEquals(3, HistoryText.minutes(week[0], surface))
        assertEquals("Home, minutes a day: Sunday 3, today 4.", HistoryText.minutesDescription("Home", surface, week, Locale.ENGLISH))
    }

    @Test fun dayLetters() {
        assertEquals("M", HistoryText.dayLetter(today, Locale.ENGLISH))
        assertEquals("S", HistoryText.dayLetter(today.minusDays(1), Locale.ENGLISH))
    }
}
