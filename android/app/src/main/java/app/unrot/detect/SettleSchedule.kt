package app.unrot.detect

/**
 * When the detector's next settle runs. A scroll or window change waits for [SETTLE_MS] of
 * quiet, pushing back a settle already waiting, but never past [MAX_WAIT_MS] after that one was
 * first asked for: a screen that never stops scrolling (a TikTok LIVE chat) must still get
 * settles, or a time-up block never comes. Any other request is a quick check after
 * [CHECK_DELAY_MS], and leaves a waiting settle as it is.
 *
 * Pure: times are uptimeMillis, and the caller posts the settle. Worker thread only.
 */
internal class SettleSchedule {
    /** When the settle that's waiting was first asked for; null when none waits. */
    private var waitingSince: Long? = null

    val pending: Boolean get() = waitingSince != null

    /**
     * A settle is asked for at [now]. Returns the delay to post it after (replacing any waiting
     * one), or null to leave the waiting one as it is.
     */
    fun request(now: Long, debounce: Boolean): Long? {
        val since = waitingSince
        if (since == null) {
            waitingSince = now
            return if (debounce) SETTLE_MS else CHECK_DELAY_MS
        }
        if (!debounce) return null
        val latest = since + MAX_WAIT_MS
        return if (now >= latest) null else minOf(SETTLE_MS, latest - now)
    }

    /** The settle runs now. */
    fun ran() {
        waitingSince = null
    }

    companion object {
        const val SETTLE_MS = 500L
        const val CHECK_DELAY_MS = 300L
        const val MAX_WAIT_MS = 2000L
    }
}
