package app.unrot.block

/** One timed surface for the bubble: its short name, seconds used today and the limit (0 = none). */
data class TimedUsage(val surface: String, val name: String, val usedSeconds: Int, val limitMinutes: Int)

/**
 * What the floating counter shows: a short [collapsed] text, and when expanded a [title] over
 * [rows] (label to value).
 */
data class BubbleState(val collapsed: String, val title: String, val rows: List<Pair<String, String>>)

object BubbleText {
    /**
     * On a timed tab (Instagram Home or Explore) the bubble is just a timer icon; elsewhere it
     * shows the reel count. Tapped, it lists reels and every timer of the app.
     */
    fun build(reels: Int, budget: Int, timed: List<TimedUsage>, currentSurface: String?): BubbleState {
        val onTimedTab = timed.any { it.surface == currentSurface }
        val collapsed = if (onTimedTab) TIMER_ICON else "🧠 $reels"
        val rows = listOf("Reels" to "$reels / $budget") + timed.map { it.name to longLabel(it) }
        return BubbleState(collapsed, "Today", rows)
    }

    const val TIMER_ICON = "⏱"

    /** "11:48", or "Used", or the time used when there is no limit. */
    fun shortLabel(t: TimedUsage): String = when {
        t.limitMinutes <= 0 -> clock(t.usedSeconds)
        Budget.timeOver(t.usedSeconds, t.limitMinutes) -> "Used"
        else -> clock(t.limitMinutes * 60 - t.usedSeconds)
    }

    /** "11:48 left", "Used", or "3:12" (no limit). */
    fun longLabel(t: TimedUsage): String = when {
        t.limitMinutes <= 0 -> clock(t.usedSeconds)
        Budget.timeOver(t.usedSeconds, t.limitMinutes) -> "Used"
        else -> "${clock(t.limitMinutes * 60 - t.usedSeconds)} left"
    }

    /** 0:05, 11:48, 1:02:03. */
    fun clock(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        val h = s / 3600
        val m = s % 3600 / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }
}
