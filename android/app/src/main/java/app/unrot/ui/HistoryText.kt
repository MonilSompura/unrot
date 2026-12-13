package app.unrot.ui

import app.unrot.data.DayUsage
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Words for the "Last 7 days" section. Pure, so it's tested on the JVM. */
object HistoryText {
    /**
     * "Yesterday 23 reels · −30% vs the day before". Without a tracked day before, just
     * "Yesterday 23 reels"; on the first day, "Counting started today". [days] is oldest first.
     */
    fun yesterday(days: List<DayUsage>): String? {
        val yesterday = days.getOrNull(days.size - 2) ?: return null
        if (!yesterday.tracked) return "Counting started today"
        val line = "Yesterday ${reels(yesterday.reels)}"
        val before = days.getOrNull(days.size - 3)?.takeIf { it.tracked } ?: return line
        return "$line · ${change(yesterday.reels, before.reels)}"
    }

    /** "−30% vs the day before", "+15% vs the day before", "same as the day before", ... */
    fun change(now: Int, before: Int): String {
        if (now == before) return "same as the day before"
        if (before == 0) return "up from 0 the day before"
        val percent = ((now - before) * 100.0 / before).roundToInt()
        return when {
            percent == 0 -> "about the same as the day before"
            percent > 0 -> "+$percent% vs the day before"
            else -> "−${-percent}% vs the day before" // a real minus sign, not a hyphen
        }
    }

    fun reels(n: Int): String = if (n == 1) "1 reel" else "$n reels"

    /** "M", "T", ... under each bar. */
    fun dayLetter(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)

    /** What TalkBack reads for the chart: every day's reels, then the budget. */
    fun chartDescription(days: List<DayUsage>, budget: Int, locale: Locale = Locale.getDefault()): String =
        "Reels in the last ${days.size} days: " +
            perDay(days, locale) { it.reels.toString() } +
            ". Budget $budget a day."

    /** What TalkBack reads for one minutes row, e.g. "Home, minutes a day: Monday 3, ..., today 4." */
    fun minutesDescription(name: String, surface: String, days: List<DayUsage>, locale: Locale = Locale.getDefault()): String =
        "$name, minutes a day: " + perDay(days, locale) { minutes(it, surface).toString() } + "."

    /** Whole minutes on [surface] that day. */
    fun minutes(day: DayUsage, surface: String): Int = day.secondsOn(surface) / 60

    private fun perDay(days: List<DayUsage>, locale: Locale, value: (DayUsage) -> String): String =
        days.mapIndexed { i, day ->
            val name = if (i == days.lastIndex) "today" else day.date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            "$name ${if (day.tracked) value(day) else "no data"}"
        }.joinToString(", ")
}
