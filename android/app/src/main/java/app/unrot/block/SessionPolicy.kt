package app.unrot.block

import java.time.LocalTime

/**
 * Rules for the friction features: the pause before Reels, the stopping cue and bedtime.
 * Pure: no Android, and the time is always passed in.
 *
 * Why (docs/research.md):
 * - A short pause with a one-tap close stopped 36% of opens, and opens fell 57% over 6 weeks;
 *   the dismiss option mattered most (Grüning et al. 2023, PNAS).
 * - The more effort it takes to get in, the more people give up (LocknType, Kim et al. 2019),
 *   so the pause grows with each open after the third of the day.
 * - Most exits from an endless feed come from outside it, so a cue inside the feed helps people
 *   notice (Rixen et al. 2023; Zhang et al. 2022).
 * - No phone 30 minutes before bed: fell asleep 12 minutes sooner (He et al. 2020, PLoS One).
 */
object SessionPolicy {
    /** A reels session ends once its feed hasn't been seen for this long. */
    const val SESSION_GAP_MILLIS = 3 * 60_000L

    const val DEFAULT_PROMPT = "What are you here for?"
    const val MAX_PROMPT_LENGTH = 80

    /** Continue unlocks after [PAUSE_SECONDS], plus [PAUSE_STEP_SECONDS] for each open after the [FREE_OPENS]rd today. */
    const val PAUSE_SECONDS = 5
    const val PAUSE_STEP_SECONDS = 2
    const val FREE_OPENS = 3
    const val MAX_PAUSE_SECONDS = 15

    /** The stopping cue comes after every N reels in one session; 0 = off. */
    val CUE_CHOICES = listOf(0, 10, 20, 30)
    const val DEFAULT_CUE_EVERY = 20
    const val CUE_WAIT_SECONDS = 3

    const val DEFAULT_BEDTIME_START = 23
    const val DEFAULT_BEDTIME_END = 7

    /**
     * Landing on a reels feed starts a new session if the app had none, or its feed was last seen
     * [SESSION_GAP_MILLIS] ago or more. Midnight alone doesn't: that would pause someone mid-scroll.
     */
    fun isNewSession(lastSeenMillis: Long?, nowMillis: Long): Boolean {
        if (lastSeenMillis == null) return true
        val away = nowMillis - lastSeenMillis
        return away < 0 || away >= SESSION_GAP_MILLIS
    }

    /** Pause at the start of a session, unless the pause is off or the feed is blocked anyway. */
    fun shouldPause(pauseOn: Boolean, newSession: Boolean, blocked: Boolean): Boolean = pauseOn && newSession && !blocked

    /** Seconds before Continue unlocks. [opensToday] includes this open. */
    fun pauseSeconds(opensToday: Int): Int =
        (PAUSE_SECONDS + PAUSE_STEP_SECONDS * (opensToday - FREE_OPENS).coerceAtLeast(0)).coerceAtMost(MAX_PAUSE_SECONDS)

    /** True when the stopping cue should follow the [reels]th reel of a session. [every] 0 = off. */
    fun cueDue(reels: Int, every: Int): Boolean = every > 0 && reels > 0 && reels % every == 0

    /** The next cue setting up or down [CUE_CHOICES] (Off, 10, 20, 30), stopping at either end. */
    fun stepCue(every: Int, up: Boolean): Int {
        val i = CUE_CHOICES.indexOf(validCue(every))
        return CUE_CHOICES[(i + if (up) 1 else -1).coerceIn(0, CUE_CHOICES.lastIndex)]
    }

    /** A saved cue setting, or the default if it isn't one of [CUE_CHOICES]. */
    fun validCue(every: Int): Int = if (every in CUE_CHOICES) every else DEFAULT_CUE_EVERY

    /**
     * Is [time] inside bedtime, from [start]:00 up to [end]:00? A start after the end crosses
     * midnight (23 to 7 covers 23:00 to 06:59). The same hour twice means no bedtime.
     */
    fun inBedtime(time: LocalTime, start: Int, end: Int): Boolean {
        val h = time.hour
        return when {
            start == end -> false
            start < end -> h in start until end
            else -> h >= start || h < end
        }
    }

    /** Bedtime blocks Reels and the timed tabs, except during the emergency break. */
    fun bedtimeBlocks(enabled: Boolean, time: LocalTime, start: Int, end: Int, nowMillis: Long, breakUntilMillis: Long): Boolean =
        enabled && inBedtime(time, start, end) && nowMillis >= breakUntilMillis

    /** In Beast Mode, bedtime can't be changed while it's on. */
    fun bedtimeLocked(beastMode: Boolean, enabled: Boolean, time: LocalTime, start: Int, end: Int): Boolean =
        beastMode && enabled && inBedtime(time, start, end)

    /** Moves a bedtime hour by [delta] around the clock, skipping [other] so the window never becomes empty. */
    fun stepHour(hour: Int, delta: Int, other: Int): Int {
        val next = (hour + delta).mod(24)
        return if (next == other) (next + delta).mod(24) else next
    }

    /** The user's own question, cleaned up: one line, at most [MAX_PROMPT_LENGTH] characters. */
    fun cleanPrompt(text: String): String = text.replace(WHITESPACE, " ").trim().take(MAX_PROMPT_LENGTH).trim()

    /** The question the pause asks: the user's own, or [DEFAULT_PROMPT]. */
    fun prompt(custom: String): String = cleanPrompt(custom).ifEmpty { DEFAULT_PROMPT }

    private val WHITESPACE = Regex("\\s+")
}
