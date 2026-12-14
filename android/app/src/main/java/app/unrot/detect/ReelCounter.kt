package app.unrot.detect

import kotlin.math.min

/**
 * Decides when a new reel is on screen, by comparing the texts of the reel now on screen
 * ([FeedParser.reelParts]) with the previous one. It does not rely on scroll events: real
 * YouTube Shorts sends none for most swipes (measured on the emulator, 0 events for 6 swipes).
 *
 * - Labels that appear on every reel ("Save", "Share this video", "Remix"...) are learned per app
 *   and ignored, so only identifying texts (channel, title, like count) are compared.
 * - New reel = fewer than [SAME_REEL] of the identifying texts are shared, or at least
 *   [MIN_CHANGED] disappeared and [MIN_CHANGED] new ones appeared. A like tap or a hidden
 *   overlay doesn't count as a new reel.
 * - A mid-swipe screen that shows the old reel plus parts of the next one is not taken as the
 *   reference, so the next reel still counts once it settles.
 * - Leaving the feed and coming back to the same reel doesn't count it again.
 * - Nothing counts while the list is moving ([Motion.MOVING], e.g. a drag that snaps back). If
 *   motion is unknown, the screen must look the same on two checks in a row first.
 *
 * Thread-safe; shared across service restarts in the same process.
 */
class ReelCounter {
    private var lastPkg: String? = null
    private var lastParts: Set<String>? = null
    private val boilerplate = HashMap<String, MutableSet<String>>()
    private var pendingPkg: String? = null
    private var pendingParts: Set<String>? = null

    /** Returns true if [parts] (texts of the reel on screen in [pkg]) show a new reel. */
    @Synchronized
    fun onFeedSettled(pkg: String, parts: Collection<String>?, motion: Motion = Motion.REST): Boolean {
        val current = parts.orEmpty().toSet()
        when (motion) {
            Motion.MOVING -> {
                pendingParts = null
                return false
            }
            Motion.UNKNOWN -> if (pendingPkg != pkg || pendingParts != current) {
                pendingPkg = pkg
                pendingParts = current
                return false // wait: count only once the screen stops changing
            }
            Motion.REST -> Unit
        }
        pendingParts = null
        val generic = boilerplate[pkg].orEmpty()
        val a = current - generic
        // Too little on screen to tell reels apart (mid-swipe, loading, or a lone "Subscribe";
        // real reel screens show 9-19 texts): wait for a fuller frame. Adopting such a frame as
        // the reference would make every later reel that shows the same label look the same.
        if (current.size < MIN_TEXTS_ON_SCREEN || a.isEmpty()) return false

        val previous = lastParts.takeIf { lastPkg == pkg }
        if (previous == null) {
            adopt(pkg, current)
            return true
        }
        val b = previous - generic
        val shared = a.intersect(b).size
        val similarity = if (b.isEmpty()) 0.0 else shared.toDouble() / min(a.size, b.size)
        // Several identifying texts gone AND several new ones: a different reel, even before the
        // generic labels are learned. A like or subscribe tap changes only one or two.
        val clearlyDifferent = (b - a).size >= MIN_CHANGED && (a - b).size >= MIN_CHANGED

        if (clearlyDifferent || similarity < LEARN_BOILERPLATE_BELOW) {
            boilerplate.getOrPut(pkg) { HashSet() } += current.intersect(previous)
        }
        if (clearlyDifferent || similarity < SAME_REEL) {
            adopt(pkg, current)
            return true
        }
        // Same reel. Only take this view as the new reference if it's about as full as the old
        // one: a much bigger one is a mid-swipe screen (old reel plus the start of the next), and
        // a much smaller one (overlay hidden) would make later reels look alike.
        if (kotlin.math.abs(a.size - b.size) <= MAX_EXTRA_PARTS) adopt(pkg, current)
        return false
    }

    private fun adopt(pkg: String, parts: Set<String>) {
        lastPkg = pkg
        lastParts = parts
    }

    companion object {
        const val SAME_REEL = 0.7
        const val LEARN_BOILERPLATE_BELOW = 0.3
        const val MAX_EXTRA_PARTS = 2
        const val MIN_CHANGED = 3
        const val MIN_TEXTS_ON_SCREEN = 3
    }
}
