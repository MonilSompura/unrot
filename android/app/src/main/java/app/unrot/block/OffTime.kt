package app.unrot.block

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * When protection was off, and why. The detector leaves a heartbeat every minute while it runs
 * and an "off since" mark when it's switched off; when it comes back, [period] works out the gap.
 */
object OffTime {
    /** Show the banner once today's off time is over a minute. */
    const val BANNER_MIN_SECONDS = 60
    /** A gap longer than this is cut to its last days (only recent days are ever shown). */
    const val MAX_DAYS = 31L
    private const val DAY_MS = 24 * 60 * 60_000L

    enum class Reason(val label: String) {
        SETTINGS("turned off in Settings"),
        FORCE_STOP("force-stopped"),
        OTHER("stopped by the phone"),
    }

    /**
     * One reading of every clock: trusted time [ms], the wall clock, elapsedRealtime, uptimeMillis
     * (doesn't count deep sleep) and the boot count.
     */
    data class Mark(val ms: Long, val wallMs: Long, val elapsedMs: Long, val uptimeMs: Long, val boot: Int) {
        fun encode(): String = "$ms,$wallMs,$elapsedMs,$uptimeMs,$boot"

        companion object {
            fun decode(text: String): Mark? {
                val v = text.split(',').mapNotNull(String::toLongOrNull)
                return if (v.size == 5) Mark(v[0], v[1], v[2], v[3], v[4].toInt()) else null
            }
        }
    }

    /** A death of the app's process, from ActivityManager (API 30+): when (wall clock) and whether the user asked for it. */
    data class Exit(val wallMs: Long, val userRequested: Boolean)

    /** Protection was off from [fromMs] to [toMs] (trusted time). */
    data class Period(val fromMs: Long, val toMs: Long, val reason: Reason) {
        val seconds: Long get() = (toMs - fromMs) / 1000
    }

    /**
     * The gap to record when the detector reconnects at [now], or null if there was none.
     *
     * - [offSince] (set when the service was switched off): off since then, "turned off in Settings".
     * - Otherwise it was killed after its last [heartbeat]. A user-requested exit after that
     *   heartbeat is a force-stop, counted from the exit. Another exit counts from its time.
     * - With no exit record (before Android 11), only time the phone was awake since the last
     *   heartbeat counts, so a night of deep sleep isn't mistaken for a gap.
     * - Time the phone itself was off doesn't count, and after a restart Unrot comes back on its
     *   own, so a gap of unknown cause across a restart is no gap.
     */
    fun period(now: Mark, offSince: Mark?, heartbeat: Mark?, exits: List<Exit>): Period? {
        val mark: Mark
        val start: Long
        val reason: Reason
        if (offSince != null) {
            mark = offSince
            start = offSince.ms
            reason = Reason.SETTINGS
        } else {
            mark = heartbeat ?: return null // first start: nothing to compare with
            val after = exits.filter { it.wallMs > mark.wallMs }
            val death = after.filter { it.userRequested }.minByOrNull { it.wallMs } ?: after.minByOrNull { it.wallMs }
            reason = if (death?.userRequested == true) Reason.FORCE_STOP else Reason.OTHER
            start = if (death != null) {
                mark.ms + (death.wallMs - mark.wallMs)
            } else {
                now.ms - (now.uptimeMs - mark.uptimeMs)
            }
        }
        if (mark.ms >= now.ms) return null
        val rebooted = !TrustedClock.sameBoot(mark.boot, mark.elapsedMs, now.boot, now.elapsedMs)
        if (rebooted && reason == Reason.OTHER) return null
        val bootStart = now.ms - now.elapsedMs
        val from = (if (rebooted) maxOf(start, bootStart) else start)
            .coerceIn(maxOf(mark.ms, now.ms - MAX_DAYS * DAY_MS), now.ms)
        return if (now.ms - from >= 1000) Period(from, now.ms, reason) else null
    }

    /** Splits [fromMs]..[toMs] into whole seconds per local day. */
    fun secondsByDay(fromMs: Long, toMs: Long, zone: ZoneId): Map<LocalDate, Int> {
        val days = LinkedHashMap<LocalDate, Int>()
        var t = fromMs
        while (t < toMs) {
            val day = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
            val end = minOf(toMs, day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            days[day] = (days[day] ?: 0) + ((end - t) / 1000).toInt()
            t = end
        }
        return days.filterValues { it > 0 }
    }

    /** The reason behind most of a day's off time. */
    fun mainReason(secondsByReason: Map<Reason, Int>): Reason? =
        secondsByReason.filterValues { it > 0 }.maxByOrNull { it.value }?.key

    /** "Unrot was off for 2 h 10 min today (turned off in Settings)". */
    fun banner(seconds: Int, reason: Reason?): String =
        "Unrot was off for ${duration(seconds)} today" + (reason?.let { " (${it.label})" } ?: "")

    /** "45 min", "2 h", "2 h 10 min" (at least 1 min). */
    fun duration(seconds: Long): String {
        val minutes = (seconds / 60).coerceAtLeast(1)
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0L -> "$m min"
            m == 0L -> "$h h"
            else -> "$h h $m min"
        }
    }

    fun duration(seconds: Int): String = duration(seconds.toLong())
}
