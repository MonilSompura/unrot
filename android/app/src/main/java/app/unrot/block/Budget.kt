package app.unrot.block

import java.time.LocalDate
import java.time.temporal.IsoFields

/** Daily reel budget, weekly emergency break and Beast Mode rules. */
object Budget {
    const val BREAK_MINUTES = 5
    const val BREAK_WAIT_SECONDS = 10
    const val MIN_BUDGET = 5
    const val MAX_BUDGET = 200

    fun isOver(reelsToday: Int, budget: Int): Boolean = reelsToday >= budget

    /** How full the day's budget is, for the meter: normal, then warning from 70%, then used. */
    enum class Level { NORMAL, WARNING, USED }

    fun level(reelsToday: Int, budget: Int): Level = when {
        isOver(reelsToday, budget) -> Level.USED
        reelsToday >= budget * WARNING_SHARE -> Level.WARNING
        else -> Level.NORMAL
    }

    private const val WARNING_SHARE = 0.7

    // ---- time limits (Instagram Home, Explore). 0 minutes = no limit.
    const val TIME_STEP_MINUTES = 5
    const val MAX_TIME_MINUTES = 180

    fun timeOver(usedSeconds: Int, limitMinutes: Int): Boolean = limitMinutes > 0 && usedSeconds >= limitMinutes * 60

    fun timeLevel(usedSeconds: Int, limitMinutes: Int): Level =
        if (limitMinutes <= 0) Level.NORMAL else level(usedSeconds, limitMinutes * 60)

    fun shouldBlockTime(usedSeconds: Int, limitMinutes: Int, blockEnabled: Boolean, nowMillis: Long, breakUntilMillis: Long): Boolean =
        blockEnabled && timeOver(usedSeconds, limitMinutes) && nowMillis >= breakUntilMillis

    fun shouldBlock(reelsToday: Int, budget: Int, blockEnabled: Boolean, nowMillis: Long, breakUntilMillis: Long): Boolean =
        blockEnabled && isOver(reelsToday, budget) && nowMillis >= breakUntilMillis

    /** One break per ISO week, never in Beast Mode. */
    fun breakAvailable(beastMode: Boolean, lastBreakWeek: String?, thisWeek: String): Boolean =
        !beastMode && lastBreakWeek != thisWeek

    /** In Beast Mode, once the budget is used you can't raise it or switch blocking off that day. */
    fun settingsLocked(beastMode: Boolean, reelsToday: Int, budget: Int): Boolean =
        beastMode && isOver(reelsToday, budget)

    fun isoWeek(date: LocalDate): String =
        "%d-W%02d".format(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
}
