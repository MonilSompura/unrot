package app.unrot.block

/** The words on the pause before Reels, the stopping cue and the bedtime block. */
object FrictionText {
    const val CLOSE = "Close"
    const val KEEP_GOING = "Keep going?"
    const val BEDTIME_ICON = "🌙"
    const val BEDTIME_TITLE = "Time to wind down"

    /** "Opened Reels 4× today". */
    fun opened(surface: String, opens: Int): String = "Opened $surface $opens× today"

    /** "20 reels in a row". */
    fun inARow(reels: Int): String = "$reels reels in a row"

    /** "Continue in 7s", then "Continue". */
    fun continueLabel(secondsLeft: Int): String = if (secondsLeft > 0) "Continue in ${secondsLeft}s" else "Continue"

    /** "07:00". */
    fun hour(h: Int): String = h.mod(24).toString().padStart(2, '0') + ":00"

    /** "Bedtime until 07:00". */
    fun bedtimeUntil(end: Int): String = "Bedtime until ${hour(end)}"

    fun bedtimeMessage(appName: String, tabBar: Boolean): String =
        if (tabBar) "The rest of $appName still works: use the tabs below." else "Put the phone away. You'll fall asleep sooner."

    /** The cue setting: "Every 20" or "Off". */
    fun cueValue(every: Int): String = if (every > 0) "Every $every" else "Off"

    /** The quiet line in the app: "Opened Reels 5× today · closed 3×"; null before the first open. */
    fun todayLine(opens: Int, closes: Int): String? = when {
        opens <= 0 && closes <= 0 -> null
        closes <= 0 -> "Opened Reels $opens× today"
        else -> "Opened Reels $opens× today · closed $closes×"
    }

    /** "Reels" from "Instagram Reels", "Shorts" from "YouTube Shorts". */
    fun surfaceName(label: String, appName: String): String = label.removePrefix(appName).trim().ifEmpty { label }
}
