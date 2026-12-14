package app.unrot.data

import java.time.LocalDate
import java.time.format.DateTimeParseException

/** One day's use: reels from every app together, and seconds per timed surface ("<package>/<key>"). */
data class DayUsage(
    val date: LocalDate,
    val reels: Int = 0,
    val seconds: Map<String, Int> = emptyMap(),
    /** False for days before Unrot first counted anything: those have no data, which isn't zero. */
    val tracked: Boolean = true,
) {
    fun secondsOn(surface: String): Int = seconds[surface] ?: 0
}

/**
 * Day-by-day totals from the keys [Store] writes: "count|YYYY-MM-DD|<package>" (reels) and
 * "secs|YYYY-MM-DD|<surface>" (seconds on a timed tab). Pure, so it's tested on the JVM.
 */
object History {
    private const val REELS = "count"
    private const val SECONDS = "secs"

    /** The [days] days ending with [today], oldest first. [all] is everything in Store's preferences. */
    fun lastDays(all: Map<String, *>, today: LocalDate, days: Int): List<DayUsage> {
        val reels = HashMap<LocalDate, Int>()
        val seconds = HashMap<LocalDate, MutableMap<String, Int>>()
        var first: LocalDate? = null
        for ((key, value) in all) {
            val n = value as? Int ?: continue
            val parts = key.split('|', limit = 3)
            if (parts.size != 3 || (parts[0] != REELS && parts[0] != SECONDS)) continue
            val date = parseDate(parts[1]) ?: continue
            if (first == null || date < first) first = date
            if (parts[0] == REELS) {
                reels.merge(date, n, Int::plus)
            } else {
                seconds.getOrPut(date) { HashMap() }.merge(parts[2], n, Int::plus)
            }
        }
        val start = first
        return (days - 1 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            DayUsage(
                date = date,
                reels = reels[date] ?: 0,
                seconds = seconds[date].orEmpty(),
                tracked = back == 0 || (start != null && date >= start),
            )
        }
    }

    /** The first day anything was counted (reels or seconds), or null if nothing ever was. */
    fun firstDay(all: Map<String, *>): LocalDate? = all.mapNotNull { (key, value) ->
        val parts = key.split('|', limit = 3)
        if (value is Int && parts.size == 3 && (parts[0] == REELS || parts[0] == SECONDS)) parseDate(parts[1]) else null
    }.minOrNull()

    private fun parseDate(text: String): LocalDate? = try {
        LocalDate.parse(text)
    } catch (e: DateTimeParseException) {
        null
    }
}
