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
    /** How often the detector leaves a heartbeat (uptimeMillis, so none during deep sleep). */
    const val HEARTBEAT_MS = 60_000L
    /** [Mark.pid] of a mark saved before pids were kept. */
    const val NO_PID = 0
    private const val DAY_MS = 24 * 60 * 60_000L

    enum class Reason(val label: String) {
        SETTINGS("turned off in Settings"),
        FORCE_STOP("force-stopped"),
        OTHER("stopped by the phone"),
    }

    /**
     * One reading of every clock: trusted time [ms], the wall clock, elapsedRealtime, uptimeMillis
     * (doesn't count deep sleep) and the boot count, and the [pid] of the process that took it.
     */
    data class Mark(val ms: Long, val wallMs: Long, val elapsedMs: Long, val uptimeMs: Long, val boot: Int, val pid: Int = NO_PID) {
        fun encode(): String = "$ms,$wallMs,$elapsedMs,$uptimeMs,$boot,$pid"

        companion object {
            /** Also reads marks saved before the pid was kept (5 values). */
            fun decode(text: String): Mark? {
                val v = text.split(',').map { it.toLongOrNull() ?: return null }
                return when (v.size) {
                    5 -> Mark(v[0], v[1], v[2], v[3], v[4].toInt())
                    6 -> Mark(v[0], v[1], v[2], v[3], v[4].toInt(), v[5].toInt())
                    else -> null
                }
            }
        }
    }

    /**
     * A death of one of the app's processes, from ActivityManager (API 30+): its [pid], when it
     * died by the wall clock (which may have been changed), and whether the user asked for it.
     */
    data class Exit(val pid: Int, val wallMs: Long, val userRequested: Boolean)

    /** Protection was off from [fromMs] to [toMs] (trusted time). */
    data class Period(val fromMs: Long, val toMs: Long, val reason: Reason) {
        val seconds: Long get() = (toMs - fromMs) / 1000
    }

    /**
     * The gap to record when the detector reconnects at [now], or null if there was none.
     *
     * - [offSince] (set when the service was switched off): off since then, "turned off in Settings".
     * - Otherwise it was killed after its last [heartbeat]. The death of the process that left it
     *   is found in [exits] (newest first) by its pid, not by the clock, which can be changed. A
     *   user-requested death is a force-stop; any other also counts, from when it happened.
     * - That moment comes from the wall clock, so it's kept within what the clocks that can't be
     *   set allow: after the heartbeat, and within one heartbeat of awake time after it (or a newer
     *   heartbeat would exist). Across a restart, before the boot.
     * - With no exit record (before Android 11), only time the phone was awake since the last
     *   heartbeat counts, so a night of deep sleep isn't mistaken for a gap.
     * - After a restart Unrot comes back on its own, so a gap of unknown cause across a restart is
     *   no gap. Switched off or force-stopped, it stays off through a restart, so that counts from
     *   when it went off (with the time the phone was off: nothing tells when it shut down).
     */
    fun period(now: Mark, offSince: Mark?, heartbeat: Mark?, exits: List<Exit>): Period? {
        val mark = offSince ?: heartbeat ?: return null // first start: nothing to compare with
        if (mark.ms >= now.ms) return null
        val rebooted = !TrustedClock.sameBoot(mark.boot, mark.elapsedMs, now.boot, now.elapsedMs)
        val reason: Reason
        val start: Long
        if (offSince != null) {
            reason = Reason.SETTINGS
            start = offSince.ms
        } else {
            // In the same boot, the same pid is this very process: it never died.
            val died = mark.pid != NO_PID && (rebooted || mark.pid != now.pid)
            val death = if (died) exits.firstOrNull { it.pid == mark.pid } else null
            reason = if (death?.userRequested == true) Reason.FORCE_STOP else Reason.OTHER
            if (rebooted && reason == Reason.OTHER) return null
            start = if (death != null) {
                val latest = if (rebooted) {
                    now.ms - now.elapsedMs
                } else {
                    now.ms - (now.uptimeMs - mark.uptimeMs - HEARTBEAT_MS).coerceAtLeast(0)
                }
                (mark.ms + (death.wallMs - mark.wallMs)).coerceIn(mark.ms, maxOf(mark.ms, latest))
            } else {
                now.ms - (now.uptimeMs - mark.uptimeMs)
            }
        }
        val from = start.coerceIn(maxOf(mark.ms, now.ms - MAX_DAYS * DAY_MS), now.ms)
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
