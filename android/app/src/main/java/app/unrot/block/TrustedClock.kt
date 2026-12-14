package app.unrot.block

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * A clock that changing the phone's date or time can't fool.
 *
 * Within one boot it trusts elapsedRealtime, which counts sleep and can't be set. The wall clock
 * is followed only while it stays within [MAX_JUMP_MS] of the boot's elapsed timeline, so a jump
 * forward (a fresh day, a new weekly break) or back (a 5-minute break that lasts for hours) is
 * ignored. Because the window is fixed per boot, small steps can't add up either. Across a reboot
 * it never goes backwards.
 *
 * Time zones are left alone: dates still use the phone's zone, because people travel. What waits
 * for tomorrow waits for an instant ([startOfNextDay]), so a new zone can't bring it forward.
 *
 * Known gap: moving the clock forward and then restarting the phone is accepted, because nothing
 * on the phone can tell that apart from the phone having been off for that long.
 */
object TrustedClock {
    const val MAX_JUMP_MS = 5 * 60_000L
    const val UNKNOWN_BOOT = -1

    /**
     * What's kept between readings: the [boot] it belongs to (Settings.Global.BOOT_COUNT), the
     * trusted time when elapsedRealtime was 0 in that boot ([baseMs]), and the last time handed
     * out ([lastMs], never goes backwards) with its elapsedRealtime.
     */
    data class State(val boot: Int, val baseMs: Long, val lastMs: Long, val lastElapsedMs: Long) {
        fun encode(): String = "$boot,$baseMs,$lastMs,$lastElapsedMs"

        companion object {
            fun decode(text: String): State? {
                val v = text.split(',').mapNotNull(String::toLongOrNull)
                return if (v.size == 4) State(v[0].toInt(), v[1], v[2], v[3]) else null
            }
        }
    }

    /** A trusted time ([ms] since the epoch), the state to keep, and whether it's a boot's first reading. */
    data class Reading(val ms: Long, val state: State, val newBoot: Boolean)

    /**
     * Reads the trusted time from the wall clock ([wallMs], System.currentTimeMillis), [elapsedMs]
     * (SystemClock.elapsedRealtime), the [boot] count and the [state] kept from the last reading.
     */
    fun read(wallMs: Long, elapsedMs: Long, boot: Int, state: State?): Reading {
        if (state == null || !sameBoot(state.boot, state.lastElapsedMs, boot, elapsedMs)) {
            // First reading ever, or the phone restarted: take the wall clock, but never go backwards.
            val ms = if (state == null) wallMs else maxOf(wallMs, state.lastMs)
            return Reading(ms, State(boot, ms - elapsedMs, ms, elapsedMs), newBoot = true)
        }
        val expected = state.baseMs + elapsedMs
        val candidate = if (abs(wallMs - expected) <= MAX_JUMP_MS) wallMs else expected
        val ms = maxOf(candidate, state.lastMs)
        return Reading(ms, state.copy(lastMs = ms, lastElapsedMs = elapsedMs), newBoot = false)
    }

    /**
     * Whether a reading (boot [bootB], elapsedRealtime [elapsedB]) is in the same boot as an
     * earlier one. elapsedRealtime only resets at boot; the boot count settles it when known.
     */
    fun sameBoot(bootA: Int, elapsedA: Long, bootB: Int, elapsedB: Long): Boolean =
        elapsedB >= elapsedA && (bootA == UNKNOWN_BOOT || bootB == UNKNOWN_BOOT || bootA == bootB)

    /** The instant the day after the one at [ms] starts in [zone] (its first moment, even on a DST day). */
    fun startOfNextDay(ms: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
}
