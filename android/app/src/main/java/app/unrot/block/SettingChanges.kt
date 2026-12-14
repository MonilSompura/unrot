package app.unrot.block

import java.time.LocalDate
import java.time.ZoneId

/**
 * Loosen tomorrow, tighten now. A change that makes a limit looser (more reels, more minutes, no
 * time limit, blocking or Beast Mode off, less or no bedtime) waits until the next day. A stricter
 * one applies at once and drops any waiting loosening of the same setting. In Allcott, Gentzkow &
 * Song (AER 2022), limits that could only be loosened for the next day cut use by 16%.
 *
 * The next day is a trusted instant: the next midnight in the time zone of the moment the change
 * was asked for. Moving to a zone where it's already tomorrow doesn't bring it forward.
 *
 * During the setup period (the first 24 hours after first launch) every change applies at once.
 */
object SettingChanges {
    const val SETUP_MS = 24 * 60 * 60_000L

    /** A limit setting. Its value is an Int: reels, minutes (0 = no limit), 1/0 for a switch, or a [BedtimeWindow.value]. */
    sealed class Limit(val key: String) {
        data object Reels : Limit("reels")

        /** A daily time limit; [defaultMinutes] applies until the user changes it. */
        data class Minutes(val surface: String, val defaultMinutes: Int) : Limit(Limit.MINUTES_PREFIX + surface)

        data object Blocking : Limit("blocking")
        data object BeastMode : Limit("beastMode")

        /** Bedtime, on or off with its hours. Switching it off, a later start or an earlier end loosens it. */
        data object Bedtime : Limit("bedtime")

        companion object {
            const val MINUTES_PREFIX = "minutes|"
        }
    }

    /** A loosening waiting for its moment: [value] applies once the trusted time reaches [fromMs]. */
    data class Pending(val value: Int, val fromMs: Long) {
        fun encode(): String = "$value|$fromMs"

        companion object {
            /** Also reads what older versions saved, the day it applied from ("35|2026-12-15"): that day's start in [zone]. */
            fun decode(text: String, zone: ZoneId): Pending? {
                val value = text.substringBefore('|').toIntOrNull() ?: return null
                val from = text.substringAfter('|', "")
                val fromMs = from.toLongOrNull()
                    ?: runCatching { LocalDate.parse(from).atStartOfDay(zone).toInstant().toEpochMilli() }.getOrNull()
                    ?: return null
                return Pending(value, fromMs)
            }
        }
    }

    sealed interface Outcome {
        /** Apply [value] now, and drop any waiting change of this setting. */
        data class Now(val value: Int) : Outcome

        /** Keep today's value; [pending] takes over tomorrow. */
        data class Later(val pending: Pending) : Outcome
    }

    /** Keeps a value in its allowed range. */
    fun clamp(limit: Limit, value: Int): Int = when (limit) {
        Limit.Reels -> value.coerceIn(Budget.MIN_BUDGET, Budget.MAX_BUDGET)
        is Limit.Minutes -> value.coerceIn(0, Budget.MAX_TIME_MINUTES)
        Limit.Blocking, Limit.BeastMode -> if (value != 0) 1 else 0
        Limit.Bedtime -> BedtimeWindow.of(value).value
    }

    /** True if going from [from] to [to] makes the limit looser. Bedtime: an hour of it would go. */
    fun loosens(limit: Limit, from: Int, to: Int): Boolean =
        if (limit == Limit.Bedtime) {
            BedtimeWindow.of(to).hours.let { kept -> BedtimeWindow.of(from).hours.any { it !in kept } }
        } else {
            slack(limit, to) > slack(limit, from)
        }

    private fun slack(limit: Limit, value: Int): Long = when (limit) {
        Limit.Reels -> value.toLong()
        is Limit.Minutes -> if (value <= 0) Long.MAX_VALUE else value.toLong()
        Limit.Blocking, Limit.BeastMode -> if (value != 0) 0L else 1L
        Limit.Bedtime -> 0L // compared hour by hour in [loosens]
    }

    /** Decides what happens when the user asks at [nowMs] (trusted), in [zone], to change [limit] from [current] to [requested]. */
    fun decide(limit: Limit, current: Int, requested: Int, nowMs: Long, zone: ZoneId, inSetup: Boolean): Outcome {
        val value = clamp(limit, requested)
        return if (inSetup || !loosens(limit, current, value)) {
            Outcome.Now(value)
        } else {
            Outcome.Later(Pending(value, takesEffect(limit, current, nowMs, zone)))
        }
    }

    /**
     * When a loosening asked for at [nowMs] takes over: the next midnight in [zone]. A looser
     * bedtime also waits for the bedtime that's on, or comes next, to end ([current] is today's
     * bedtime), so it can't free tonight's.
     */
    fun takesEffect(limit: Limit, current: Int, nowMs: Long, zone: ZoneId): Long {
        val midnight = TrustedClock.startOfNextDay(nowMs, zone)
        if (limit != Limit.Bedtime) return midnight
        return maxOf(midnight, BedtimeWindow.of(current).nextEnd(nowMs, zone) ?: midnight)
    }

    /**
     * Where a − or + press goes: from the value waiting for tomorrow if there is one, so pressing
     * + twice asks for +10, and pressing − after that walks the waiting change back.
     */
    fun stepTarget(current: Int, pending: Pending?, delta: Int): Int = (pending?.value ?: current) + delta

    fun inSetup(firstLaunchMs: Long, nowMs: Long): Boolean = nowMs - firstLaunchMs in 0L until SETUP_MS

    /**
     * When the setup period began, for an install with no record of it (it's older than the
     * record): the start, in [zone], of [firstUse], the first day anything was counted, so an
     * update doesn't start a new one. [nowMs] if nothing was counted yet; never later than that.
     */
    fun firstLaunch(firstUse: LocalDate?, nowMs: Long, zone: ZoneId): Long =
        firstUse?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()?.coerceAtMost(nowMs) ?: nowMs

    /** The waiting changes whose moment has come at [nowMs] (trusted). */
    fun due(pending: Map<String, Pending>, nowMs: Long): Map<String, Pending> =
        pending.filterValues { nowMs >= it.fromMs }

    /** What the row says while a change waits: "Changes to 45 tomorrow", "Turns off tomorrow". */
    fun note(limit: Limit, value: Int): String = when (limit) {
        Limit.Reels -> "Changes to $value tomorrow"
        is Limit.Minutes -> if (value > 0) "Changes to $value min tomorrow" else "Turns off tomorrow"
        Limit.Blocking, Limit.BeastMode -> if (value != 0) "Turns on tomorrow" else "Turns off tomorrow"
        Limit.Bedtime -> BedtimeWindow.of(value).let {
            if (it.on) "Changes to ${FrictionText.hour(it.start)}–${FrictionText.hour(it.end)} tomorrow" else "Turns off tomorrow"
        }
    }
}
