package app.unrot.ui.widget

/**
 * Spaces out redraws. An urgent request runs now; any other runs at most once per
 * [intervalMs]. A request that has to wait is folded into the next run, never dropped, so the
 * latest numbers always get drawn. Times are milliseconds on one monotonic clock.
 */
class Throttle(private val intervalMs: Long) {
    private var lastRun: Long? = null
    private var scheduledAt: Long? = null

    /** How long to wait before running, or null when a run already scheduled covers this request. */
    fun request(now: Long, urgent: Boolean = false): Long? {
        val last = lastRun
        val due = if (urgent || last == null) now else maxOf(now, last + intervalMs)
        val scheduled = scheduledAt
        if (scheduled != null && scheduled <= due) return null
        scheduledAt = due
        return due - now
    }

    /** Call when the run happens. */
    fun ran(now: Long) {
        lastRun = now
        scheduledAt = null
    }
}
