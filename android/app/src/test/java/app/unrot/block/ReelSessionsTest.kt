package app.unrot.block

import app.unrot.block.ReelSessions.Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelSessionsTest {
    private val ig = "com.instagram.android"
    private val yt = "com.google.android.youtube"
    private val day = "2026-12-14"
    private val sec = 1000L
    private val min = 60 * sec

    private fun ReelSessions.land(
        at: Long,
        pkg: String = ig,
        blocked: Boolean = false,
        pause: Boolean = true,
        cue: Int = 20,
        date: String = day,
    ) = onReels(pkg, at, date, blocked, pause, cue)

    /** Lands, taps Continue, and returns the session id. */
    private fun ReelSessions.watching(at: Long = 0, pkg: String = ig): Long = land(at, pkg).session.also { proceed(pkg, it) }

    private fun ReelSessions.count(times: Int, cue: Int = 20, pkg: String = ig): ReelSessions.Step? {
        var last: ReelSessions.Step? = null
        repeat(times) { last = onCounted(pkg, cue, blockedNext = false) }
        return last
    }

    @Test fun firstLandingTodayOpensASessionBehindThePause() {
        val step = ReelSessions().land(0)
        assertTrue(step.opened)
        assertEquals(Card.PAUSE, step.card)
        assertFalse("no counting while the pause is up", step.letsCount)
    }

    @Test fun continueLetsReelsCount() {
        val s = ReelSessions()
        s.watching()
        val next = s.land(sec)
        assertFalse(next.opened)
        assertEquals(Card.NONE, next.card)
        assertTrue(next.letsCount)
    }

    @Test fun shortTripsElsewhereKeepTheSession() {
        val s = ReelSessions()
        s.watching()
        // two minutes in DMs: the service just doesn't report the feed
        val back = s.land(2 * min)
        assertFalse(back.opened)
        assertTrue(back.letsCount)
    }

    @Test fun threeMinutesAwayStartsANewSessionWithAPause() {
        val s = ReelSessions()
        s.watching()
        val back = s.land(3 * min)
        assertTrue(back.opened)
        assertEquals(Card.PAUSE, back.card)
    }

    @Test fun watchingKeepsTheSessionGoing() {
        val s = ReelSessions()
        s.watching()
        (1..10).forEach { assertFalse(s.land(it * min).opened) } // seen every minute for 10 minutes
    }

    @Test fun leavingDuringThePauseShowsItAgainWithoutAnotherOpen() {
        val s = ReelSessions()
        s.land(0)
        val back = s.land(min)
        assertFalse(back.opened)
        assertEquals(Card.PAUSE, back.card)
    }

    @Test fun closeLocksTheSessionAndIsRecordedOncePerSession() {
        val s = ReelSessions()
        val first = s.land(0)
        assertTrue(s.close(ig, first.session))
        val back = s.land(30 * sec)
        assertFalse("same session", back.opened)
        assertEquals("coming straight back shows the pause again", Card.PAUSE, back.card)
        assertFalse("already recorded", s.close(ig, back.session))
    }

    @Test fun stoppingCueEveryTwentyReelsHoldsCountingUntilContinue() {
        val s = ReelSessions()
        s.watching()
        assertEquals(Card.NONE, s.count(19)!!.card)
        val cue = s.count(1)!!
        assertEquals(Card.CUE, cue.card)
        assertEquals(20, cue.reels)
        assertFalse(s.land(sec).letsCount)
        assertEquals(Card.CUE, s.land(2 * sec).card)
        s.proceed(ig, cue.session)
        assertTrue(s.land(3 * sec).letsCount)
        assertEquals(Card.NONE, s.count(19)!!.card)
        assertEquals(Card.CUE, s.count(1)!!.card)
    }

    @Test fun noCueWhenOff() {
        val s = ReelSessions()
        s.watching()
        assertEquals(Card.NONE, s.count(60, cue = 0)!!.card)
    }

    @Test fun noCueWhenTheBudgetBlocksNext() {
        val s = ReelSessions()
        s.watching()
        s.count(19)
        assertEquals(Card.NONE, s.onCounted(ig, 20, blockedNext = true)!!.card)
    }

    @Test fun switchingTheCueOffReleasesAWaitingCue() {
        val s = ReelSessions()
        s.watching()
        s.count(20)
        assertTrue(s.land(sec, cue = 0).letsCount)
    }

    @Test fun closingTheCueRestartsItsCountAndPausesTheReturn() {
        val s = ReelSessions()
        s.watching()
        val cue = s.count(10, cue = 10)!!
        assertEquals(Card.CUE, cue.card)
        assertTrue(s.close(ig, cue.session))
        val back = s.land(min, cue = 10)
        assertFalse(back.opened)
        assertEquals(Card.PAUSE, back.card)
        s.proceed(ig, back.session)
        assertEquals(1, s.count(1, cue = 10)!!.reels)
    }

    @Test fun blockedFeedOpensWithoutAPauseAndABreakCarriesOn() {
        val s = ReelSessions()
        val blocked = s.land(0, blocked = true)
        assertTrue("an attempt still counts as an open", blocked.opened)
        assertEquals(Card.NONE, blocked.card)
        assertFalse(blocked.letsCount)
        // Emergency break started from the block screen: no pause on top of its own wait.
        val onBreak = s.land(15 * sec)
        assertFalse(onBreak.opened)
        assertEquals(Card.NONE, onBreak.card)
        assertTrue(onBreak.letsCount)
    }

    @Test fun aBlockReplacesThePauseAndTheCue() {
        val s = ReelSessions()
        s.land(0)
        assertEquals(Card.NONE, s.land(sec, blocked = true).card)
        s.count(20)
        assertEquals(Card.NONE, s.land(2 * sec, blocked = true).card)
    }

    @Test fun pauseOffOpensStraightAway() {
        val step = ReelSessions().land(0, pause = false)
        assertTrue(step.opened)
        assertEquals(Card.NONE, step.card)
        assertTrue(step.letsCount)
    }

    @Test fun switchingThePauseOffReleasesAWaitingSession() {
        val s = ReelSessions()
        s.land(0)
        assertTrue(s.land(sec, pause = false).letsCount)
    }

    @Test fun midnightWhileScrollingCarriesTheSessionOnAsTheNewDaysOpen() {
        val s = ReelSessions()
        val id = s.watching()
        s.count(5)
        val pastMidnight = s.land(30 * sec, date = "2026-12-15")
        assertTrue("the new day's open", pastMidnight.opened)
        assertEquals("no pause mid-scroll", Card.NONE, pastMidnight.card)
        assertTrue(pastMidnight.letsCount)
        assertEquals("same session", id, pastMidnight.session)
        assertEquals("its cue count goes on", 6, s.count(1)!!.reels)
        assertFalse("one open per day", s.land(sec * 40, date = "2026-12-15").opened)
    }

    @Test fun midnightKeepsAPauseThatWasUp() {
        val s = ReelSessions()
        s.land(0)
        val pastMidnight = s.land(30 * sec, date = "2026-12-15")
        assertTrue(pastMidnight.opened)
        assertEquals(Card.PAUSE, pastMidnight.card)
    }

    @Test fun aNewDayAfterTheGapStartsANewSessionWithAPause() {
        val s = ReelSessions()
        val id = s.watching()
        val tomorrow = s.land(3 * min, date = "2026-12-15")
        assertTrue(tomorrow.opened)
        assertEquals(Card.PAUSE, tomorrow.card)
        assertTrue(tomorrow.session != id)
    }

    @Test fun aCloseIsRecordedAgainOnTheNewDay() {
        val s = ReelSessions()
        val first = s.land(0)
        assertTrue(s.close(ig, first.session))
        val pastMidnight = s.land(30 * sec, date = "2026-12-15")
        assertTrue(s.close(ig, pastMidnight.session))
    }

    @Test fun clearingStartsEveryAppOver() {
        val s = ReelSessions()
        val id = s.watching()
        val before = s.land(sec)
        s.clear()
        assertFalse("a card decided before is stale", s.isCurrent(before.generation))
        val again = s.land(2 * sec)
        assertTrue(again.opened)
        assertEquals(Card.PAUSE, again.card)
        assertTrue(again.session != id)
    }

    @Test fun eachAppHasItsOwnSession() {
        val s = ReelSessions()
        s.watching()
        val shorts = s.land(sec, pkg = yt)
        assertTrue(shorts.opened)
        assertEquals(Card.PAUSE, shorts.card)
        assertTrue("Instagram is still open", s.land(2 * sec).letsCount)
    }

    @Test fun aCardDecidedBeforeATapIsStale() {
        val s = ReelSessions()
        val step = s.land(0)
        assertTrue(s.isCurrent(step.generation))
        s.proceed(ig, step.session)
        assertFalse(s.isCurrent(step.generation))
        assertTrue(s.isCurrent(s.land(sec).generation))
    }

    @Test fun aTapOnAnOldSessionsCardDoesNotUnlockANewOne() {
        val s = ReelSessions()
        val old = s.land(0)
        val fresh = s.land(4 * min) // the old pause sat unseen past the gap
        assertTrue(fresh.opened)
        s.proceed(ig, old.session)
        assertEquals(Card.PAUSE, s.land(4 * min + sec).card)
        assertFalse(s.close(ig, old.session))
    }

    @Test fun unreadableScreenKeepsTheCardOnlyBriefly() {
        val s = ReelSessions()
        s.land(0)
        assertTrue(s.seenRecently(ig, 2 * sec))
        assertFalse(s.seenRecently(ig, 10 * sec))
        assertFalse(s.seenRecently(yt, 0))
    }

    @Test fun countingWithoutASessionIsIgnored() {
        assertNull(ReelSessions().onCounted(ig, 20, blockedNext = false))
    }
}
