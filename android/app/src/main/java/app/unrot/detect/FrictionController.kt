package app.unrot.detect

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import app.unrot.block.FrictionCard
import app.unrot.block.FrictionText
import app.unrot.block.Overlays
import app.unrot.block.ReelSessions
import app.unrot.block.SessionPolicy
import app.unrot.data.FrictionSettings
import app.unrot.data.Store
import app.unrot.data.TrustedTime

/**
 * Brings the pause before Reels, the stopping cue and bedtime into [ReelDetectorService]. The
 * rules are in [SessionPolicy] and [ReelSessions]; this reads the settings, records opens and
 * closes in [Store] and shows the cards. [bedtimeBlock], [onSettle] and [onCounted] run on the
 * worker thread; [render] and the card buttons on the main thread.
 */
class FrictionController(
    private val service: AccessibilityService,
    private val overlays: Overlays,
    /** Asks for a fresh check soon, e.g. after a button. */
    private val resettle: () -> Unit,
    private val log: (String) -> Unit,
) {
    /** One check's decision: whether reels may be counted, and the card to show (none = hide). */
    class Gate internal constructor(
        val letsCount: Boolean,
        internal val card: FrictionCard?,
        /** The screen couldn't be read: leave the card as it is. */
        internal val keep: Boolean,
        internal val generation: Long,
    )

    /** The bedtime block for Reels or a timed tab ([limited]), or null outside bedtime and during a break. */
    fun bedtimeBlock(rule: AppRule, limited: Boolean, tabBar: Boolean, nowMillis: Long, breakUntilMillis: Long): Overlays.BlockContent? {
        if (!limited) return null
        val f = Store.friction.value
        if (!SessionPolicy.bedtimeBlocks(f.bedtimeEnabled, TrustedTime.localTime(), f.bedtimeStart, f.bedtimeEnd, nowMillis, breakUntilMillis)) return null
        return Overlays.BlockContent(
            figure = FrictionText.BEDTIME_ICON,
            caption = FrictionText.bedtimeUntil(f.bedtimeEnd),
            title = FrictionText.BEDTIME_TITLE,
            message = FrictionText.bedtimeMessage(rule.appName, tabBar),
        )
    }

    /**
     * Every check in [rule]'s app. [onReels]: its reels feed is on screen; [known]: the screen
     * could be read; [blocked]: a limit or bedtime blocks this screen.
     */
    fun onSettle(rule: AppRule, onReels: Boolean, known: Boolean, blocked: Boolean): Gate {
        val resets = Store.resets
        if (resets != seenResets) {
            seenResets = resets
            sessions.clear() // "Reset today" (debug builds): today's sessions start over too
        }
        val now = SystemClock.elapsedRealtime()
        if (!onReels) {
            // Off the feed: hide the card (it comes back if they return within the session).
            return Gate(letsCount = false, card = null, keep = !known && sessions.seenRecently(rule.pkg, now), generation = 0)
        }
        val f = Store.friction.value
        val step = sessions.onReels(rule.pkg, now, TrustedTime.today().toString(), blocked, f.pauseEnabled, f.cueEvery)
        val opens = if (step.opened) Store.addOpen(rule.pkg) else Store.opensToday(rule.pkg)
        if (step.opened) {
            val pause = if (step.card == ReelSessions.Card.PAUSE) ", pause ${SessionPolicy.pauseSeconds(opens)}s" else ""
            log("Opened ${surface(rule)} (${opens}× today)$pause")
        }
        return gate(rule, step, opens, f)
    }

    /** After a reel was counted: the stopping cue every N reels. [blockedNext]: the budget is now used. */
    fun onCounted(rule: AppRule, current: Gate, blockedNext: Boolean): Gate {
        val f = Store.friction.value
        val step = sessions.onCounted(rule.pkg, f.cueEvery, blockedNext) ?: return current
        if (step.card == ReelSessions.Card.CUE) log("Stopping cue after ${step.reels} reels")
        return gate(rule, step, Store.opensToday(rule.pkg), f)
    }

    /** Shows or hides the card. Main thread. */
    fun render(gate: Gate, bottom: Int?) {
        val card = gate.card
        when {
            gate.keep -> Unit
            card == null -> overlays.hideCard()
            // Decided before a Close or Continue; a fresh check is on its way.
            !sessions.isCurrent(gate.generation) -> Unit
            else -> overlays.showCard(card, bottom, onClose = { close(card) }, onContinue = { proceed(card) })
        }
    }

    private fun gate(rule: AppRule, step: ReelSessions.Step, opens: Int, f: FrictionSettings): Gate {
        val card = when (step.card) {
            ReelSessions.Card.NONE -> null
            ReelSessions.Card.PAUSE -> FrictionCard(
                FrictionCard.Kind.PAUSE, rule.pkg, step.session, reels = 0,
                title = SessionPolicy.prompt(f.prompt),
                caption = FrictionText.opened(surface(rule), opens),
                waitSeconds = SessionPolicy.pauseSeconds(opens),
            )
            ReelSessions.Card.CUE -> FrictionCard(
                FrictionCard.Kind.CUE, rule.pkg, step.session, step.reels,
                title = FrictionText.inARow(step.reels),
                caption = FrictionText.KEEP_GOING,
                waitSeconds = SessionPolicy.CUE_WAIT_SECONDS,
            )
        }
        return Gate(step.letsCount, card, keep = false, generation = step.generation)
    }

    private fun close(card: FrictionCard) {
        val first = sessions.close(card.pkg, card.session)
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        overlays.hideCard()
        if (first) Store.addClose(card.pkg)
        log("${name(card)}: closed")
        resettle()
    }

    private fun proceed(card: FrictionCard) {
        sessions.proceed(card.pkg, card.session)
        overlays.hideCard()
        log("${name(card)}: continued")
        resettle()
    }

    private fun name(card: FrictionCard) = if (card.kind == FrictionCard.Kind.PAUSE) "Pause" else "Cue"

    private fun surface(rule: AppRule) = FrictionText.surfaceName(rule.label, rule.appName)

    private companion object {
        // Kept across service restarts in the same process, like the reel counter.
        val sessions = ReelSessions()
        /** [Store.resets] when [sessions] last started over. */
        @Volatile var seenResets = 0
    }
}
