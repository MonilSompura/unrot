package app.unrot.block

import java.time.LocalDate

/**
 * Loosen tomorrow, tighten now. A change that makes a limit looser (more reels, more minutes, no
 * time limit, blocking or Beast Mode off) waits until the next day. A stricter one applies at
 * once and drops any waiting loosening of the same setting. In Allcott, Gentzkow & Song (AER
 * 2022), limits that could only be loosened for the next day cut use by 16%.
 *
 * During the setup period (the first 24 hours after first launch) every change applies at once.
 */
object SettingChanges {
    const val SETUP_MS = 24 * 60 * 60_000L

    /** A limit setting. Its value is an Int: reels, minutes (0 = no limit), or 1/0 for a switch. */
    sealed class Limit(val key: String) {
        data object Reels : Limit("reels")

        /** A daily time limit; [defaultMinutes] applies until the user changes it. */
        data class Minutes(val surface: String, val defaultMinutes: Int) : Limit(Limit.MINUTES_PREFIX + surface)

        data object Blocking : Limit("blocking")
        data object BeastMode : Limit("beastMode")

        companion object {
            const val MINUTES_PREFIX = "minutes|"
        }
    }

    /** A loosening waiting for its day: [value] applies from [from] on. */
    data class Pending(val value: Int, val from: LocalDate) {
        fun encode(): String = "$value|$from"

        companion object {
            fun decode(text: String): Pending? {
                val value = text.substringBefore('|').toIntOrNull() ?: return null
                val from = runCatching { LocalDate.parse(text.substringAfter('|')) }.getOrNull() ?: return null
                return Pending(value, from)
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
    }

    /** True if going from [from] to [to] makes the limit looser. */
    fun loosens(limit: Limit, from: Int, to: Int): Boolean = slack(limit, to) > slack(limit, from)

    private fun slack(limit: Limit, value: Int): Long = when (limit) {
        Limit.Reels -> value.toLong()
        is Limit.Minutes -> if (value <= 0) Long.MAX_VALUE else value.toLong()
        Limit.Blocking, Limit.BeastMode -> if (value != 0) 0L else 1L
    }

    /** Decides what happens when the user asks to change [limit] from [current] to [requested]. */
    fun decide(limit: Limit, current: Int, requested: Int, today: LocalDate, inSetup: Boolean): Outcome {
        val value = clamp(limit, requested)
        return if (inSetup || !loosens(limit, current, value)) {
            Outcome.Now(value)
        } else {
            Outcome.Later(Pending(value, today.plusDays(1)))
        }
    }

    /**
     * Where a − or + press goes: from the value waiting for tomorrow if there is one, so pressing
     * + twice asks for +10, and pressing − after that walks the waiting change back.
     */
    fun stepTarget(current: Int, pending: Pending?, delta: Int): Int = (pending?.value ?: current) + delta

    fun inSetup(firstLaunchMs: Long, nowMs: Long): Boolean = nowMs - firstLaunchMs in 0L until SETUP_MS

    /** The waiting changes whose day has come. */
    fun due(pending: Map<String, Pending>, today: LocalDate): Map<String, Pending> =
        pending.filterValues { !it.from.isAfter(today) }

    /** What the row says while a change waits: "Changes to 45 tomorrow", "Turns off tomorrow". */
    fun note(limit: Limit, value: Int): String = when (limit) {
        Limit.Reels -> "Changes to $value tomorrow"
        is Limit.Minutes -> if (value > 0) "Changes to $value min tomorrow" else "Turns off tomorrow"
        Limit.Blocking, Limit.BeastMode -> if (value != 0) "Turns on tomorrow" else "Turns off tomorrow"
    }
}
