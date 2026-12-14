package app.unrot.block

/**
 * Reels sessions, one per app, for the pause before Reels and the stopping cue.
 *
 * A session starts when the user lands on a reels feed and the app had none yet, or its feed was
 * last seen [SessionPolicy.SESSION_GAP_MILLIS] ago. Short trips elsewhere (a DM, a profile) don't
 * end it, and neither does midnight.
 * - Every new session is an open. With the pause on, and the feed not blocked, it starts locked:
 *   the pause shows and nothing is counted until Continue.
 * - A session that runs past midnight carries on as it was (no pause mid-scroll) and counts as
 *   the new day's open.
 * - Every Nth reel counted in a session raises the stopping cue; nothing counts until Continue.
 * - Close locks the session again, so coming straight back shows the pause (without another
 *   open), and restarts the cue count. A close is recorded once per session.
 * - A block replaces the pause and the cue. The session stays open, so an emergency break
 *   doesn't add a pause on top of its own wait.
 *
 * Pure (the time is passed in) and thread-safe: checks run on the detector thread, the buttons
 * on the main thread.
 */
class ReelSessions {
    enum class Card { NONE, PAUSE, CUE }

    /** What one check decided. */
    data class Step(
        val card: Card,
        /** Reels may be counted on this check. */
        val letsCount: Boolean,
        /** A new session started here: record an open. */
        val opened: Boolean,
        val session: Long,
        /** Reels counted in this session since it started or was last closed. */
        val reels: Int,
        /** Changes with every Close or Continue, so a card decided before a tap isn't shown after it. */
        val generation: Long,
    )

    private enum class State { LOCKED, OPEN, CUE }

    private class Session(val id: Long, var date: String, var lastSeen: Long, var state: State) {
        var reels = 0
        var closeRecorded = false
    }

    private val sessions = HashMap<String, Session>()
    private var lastId = 0L
    private var generation = 0L

    /**
     * The reels feed of [pkg] is on screen. [nowMillis] must come from a clock that doesn't jump
     * (elapsedRealtime); [date] is today's local date. [blocked]: a limit or bedtime blocks it.
     */
    @Synchronized
    fun onReels(pkg: String, nowMillis: Long, date: String, blocked: Boolean, pauseOn: Boolean, cueEvery: Int): Step {
        val old = sessions[pkg]
        val s: Session
        val opened: Boolean
        if (old != null && !SessionPolicy.isNewSession(old.lastSeen, nowMillis)) {
            s = old
            opened = old.date != date // past midnight: the new day's open, without locking
            if (opened) {
                old.date = date
                old.closeRecorded = false
            }
        } else {
            val locked = SessionPolicy.shouldPause(pauseOn, newSession = true, blocked = blocked)
            s = Session(++lastId, date, nowMillis, if (locked) State.LOCKED else State.OPEN).also { sessions[pkg] = it }
            opened = true
        }
        s.lastSeen = nowMillis
        when {
            blocked -> s.state = State.OPEN // the block takes over; after a break, carry on
            s.state == State.LOCKED && !pauseOn -> s.state = State.OPEN
            s.state == State.CUE && cueEvery <= 0 -> s.state = State.OPEN
        }
        return step(s, opened = opened, blocked = blocked)
    }

    /** Forgets every session (Reset today, in debug builds): the next landing opens a new one. */
    @Synchronized
    fun clear() {
        sessions.clear()
        generation++
    }

    /** A reel was counted in [pkg]. Every Nth raises the cue, unless the budget now blocks anyway ([blockedNext]). */
    @Synchronized
    fun onCounted(pkg: String, cueEvery: Int, blockedNext: Boolean): Step? {
        val s = sessions[pkg] ?: return null
        s.reels++
        if (!blockedNext && SessionPolicy.cueDue(s.reels, cueEvery)) s.state = State.CUE
        return step(s, opened = false, blocked = false)
    }

    /** Continue was tapped on a card of [session]. */
    @Synchronized
    fun proceed(pkg: String, session: Long) {
        generation++
        sessions[pkg]?.takeIf { it.id == session }?.state = State.OPEN
    }

    /**
     * Close was tapped on a card of [session]: it locks again and its cue count restarts.
     * Returns true the first time in a session, when the close should be recorded.
     */
    @Synchronized
    fun close(pkg: String, session: Long): Boolean {
        generation++
        val s = sessions[pkg]?.takeIf { it.id == session } ?: return false
        s.state = State.LOCKED
        s.reels = 0
        if (s.closeRecorded) return false
        s.closeRecorded = true
        return true
    }

    /** The screen couldn't be read: keep a card up only if [pkg]'s feed was seen moments ago. */
    @Synchronized
    fun seenRecently(pkg: String, nowMillis: Long): Boolean =
        sessions[pkg]?.let { nowMillis - it.lastSeen in 0..RECENT_MILLIS } == true

    /** False once a Close or Continue happened after the step with this [generation] was decided. */
    @Synchronized
    fun isCurrent(generation: Long): Boolean = generation == this.generation

    private fun step(s: Session, opened: Boolean, blocked: Boolean): Step {
        val card = when {
            blocked -> Card.NONE
            s.state == State.LOCKED -> Card.PAUSE
            s.state == State.CUE -> Card.CUE
            else -> Card.NONE
        }
        return Step(card, letsCount = !blocked && s.state == State.OPEN, opened, s.id, s.reels, generation)
    }

    companion object {
        /** How long a card stays up while the screen can't be read. */
        const val RECENT_MILLIS = 5_000L
    }
}
