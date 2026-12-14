package app.unrot.block

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Bedtime as one setting: [on], from [start]:00 until [end]:00 (crossing midnight when the end is
 * before the start). Changed like a limit ([SettingChanges.Limit.Bedtime]), as one [value]: on
 * from 23 to 7 is 1_23_07, off is 0_23_07 (the hours are kept while it's off).
 */
data class BedtimeWindow(val on: Boolean, val start: Int, val end: Int) {
    val value: Int get() = (if (on) ON else 0) + start.mod(24) * 100 + end.mod(24)

    /** The hours it covers (0-23); none when it's off. Loosening = an hour of it would go. */
    val hours: Set<Int> get() = if (!on) emptySet() else (0..23).filterTo(HashSet()) { SessionPolicy.inBedtime(LocalTime.of(it, 0), start, end) }

    /** When the bedtime under way at [nowMs], or else the next one, ends in [zone]; null if it never runs. */
    fun nextEnd(nowMs: Long, zone: ZoneId): Long? {
        if (hours.isEmpty()) return null
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val started = if (SessionPolicy.inBedtime(now.toLocalTime(), start, end)) now else nextAt(now, start, zone)
        return nextAt(started, end, zone).toInstant().toEpochMilli()
    }

    companion object {
        private const val ON = 10_000

        fun of(value: Int): BedtimeWindow = BedtimeWindow(value >= ON, (value / 100 % 100).mod(24), (value % 100).mod(24))

        /** The first [hour]:00 after [t]. */
        private fun nextAt(t: ZonedDateTime, hour: Int, zone: ZoneId): ZonedDateTime {
            val sameDay = t.toLocalDate().atTime(hour, 0).atZone(zone)
            return if (sameDay.isAfter(t)) sameDay else t.toLocalDate().plusDays(1).atTime(hour, 0).atZone(zone)
        }
    }
}
