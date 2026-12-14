package app.unrot.ui.widget

import app.unrot.block.BubbleText
import app.unrot.block.Budget
import app.unrot.block.TimedUsage
import app.unrot.block.TrustedClock
import app.unrot.data.AppSettings
import app.unrot.data.Today
import app.unrot.detect.AppRule
import app.unrot.score.BrainScore
import java.time.ZoneId

/** What the home-screen widget shows. [progress] runs from 0 to [WidgetText.PROGRESS_MAX]. */
data class WidgetContent(
    val count: String,
    val caption: String,
    val progress: Int,
    val level: Budget.Level,
    val emoji: String,
    /** "Home 11:48 left · Explore 10:00 left"; empty when no app has a timed tab. */
    val timers: String,
    /** Everything above as one sentence, for TalkBack. */
    val description: String,
)

/** Builds the widget's text from today's numbers. Pure, so it's tested on the JVM. */
object WidgetText {
    const val PROGRESS_MAX = 1000
    const val NEW_DAY_DELAY_MS = 60_000L

    /** When to redraw for the new day: a minute after the next local midnight (trusted ms). */
    fun newDayRedrawAt(nowMs: Long, zone: ZoneId): Long = TrustedClock.startOfNextDay(nowMs, zone) + NEW_DAY_DELAY_MS

    fun build(today: Today, settings: AppSettings, rules: List<AppRule>): WidgetContent {
        val reels = today.total
        val budget = settings.budget
        val caption = "of $budget reels today"
        val timers = rules.flatMap { rule ->
            rule.timedTabs.map { tab ->
                val usage = TimedUsage(tab.surface, shortName(rule, tab.label), today.secondsOn(tab.surface), settings.limitMinutes(tab))
                // "11:48 left" or "3:12" (no limit) as in the app; "used" in lower case mid-line.
                val value = if (Budget.timeOver(usage.usedSeconds, usage.limitMinutes)) "used" else BubbleText.longLabel(usage)
                "${usage.name} $value"
            }
        }
        return WidgetContent(
            count = reels.toString(),
            caption = caption,
            progress = (reels.toLong() * PROGRESS_MAX / budget.coerceAtLeast(1)).toInt().coerceIn(0, PROGRESS_MAX),
            level = Budget.level(reels, budget),
            emoji = BrainScore.stage(BrainScore.health(reels)).emoji,
            timers = timers.joinToString(" · "),
            description = (listOf("Unrot: $reels $caption") + timers).joinToString(". ") + ".",
        )
    }

    /** "Home" from "Instagram Home", as on the floating counter. */
    private fun shortName(rule: AppRule, label: String): String = label.removePrefix(rule.appName).trim().ifEmpty { label }
}
