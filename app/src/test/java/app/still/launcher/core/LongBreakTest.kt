package app.still.launcher.core

import app.still.launcher.core.FocusSession.Companion.MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LongBreakTest {
    private fun session(cycles: Int = 4) = FocusSession.pomodoro(0, 25, 5, cycles, longRest = 15)

    private fun at(minutes: Int) = minutes * MINUTE

    @Test fun fourRoundsEndWithTheLongBreak() {
        val s = session()
        assertEquals(at(4 * 25 + 3 * 5 + 15), s.endAt)
        assertEquals(4, s.rounds)
        assertFalse(s.isLong(at(27)))
        assertTrue(s.isBreak(at(116)) && s.isLong(at(116)))
        assertEquals(at(14), s.periodRemaining(at(116)))
        assertTrue(s.isExpired(at(130)))
    }

    @Test fun theFifthRoundStartsAfterTheLongBreak() {
        val s = session(8)
        assertEquals(at(260), s.endAt)
        assertEquals(8, s.rounds)
        assertTrue(s.isBreak(at(129)))
        assertFalse(s.isBreak(at(130)))
        assertEquals(5, s.round(at(130)))
        assertEquals(at(25), s.periodRemaining(at(130)))
    }

    @Test fun fewerThanFourRoundsHaveNoLongBreak() {
        assertEquals(at(55), session(2).endAt)
        assertFalse(session(2).canSkip(at(31)))
    }

    @Test fun skippingWalksThroughEveryPeriod() {
        var s = session()
        var now = at(1)
        repeat(7) { s = s.skip(now) }
        assertEquals(4, s.round(now))
        assertTrue(s.isBreak(now) && s.isLong(now))
        assertEquals(at(15), s.periodRemaining(now))
        assertTrue(s.canSkip(now))
        assertTrue(s.skip(now).isExpired(now))
    }

    @Test fun restartPutsTheLongBreakBackToItsFullLength() {
        val again = session().restartPeriod(at(120))
        assertEquals(at(15), again.periodRemaining(at(120)))
    }

    @Test fun pausingInTheLongBreakHoldsTheClock() {
        val paused = session().pause(at(120))
        assertEquals(at(10), paused.periodRemaining(at(500)))
        assertEquals(at(10), paused.resume(at(500)).periodRemaining(at(500)))
    }

    @Test fun onlyFocusTimeGoesOnRecord() {
        val total = session(8).focused(at(260)).sumOf { it.last - it.first + 1 }
        assertEquals(at(200), total)
    }

    @Test fun aFocusTimeDueAfterTheLongBreakWaits() {
        val s = session(8).copy(countedFrom = at(116))
        assertNull(s.periodDue(at(129)))
        assertEquals(at(130), s.periodDue(at(131)))
    }

    @Test fun aBreakDueWaitsAndThePhoneIsOpen() {
        val due = session().periodDue(at(90))!!
        assertEquals(at(25), due)
        val waiting = session().pause(due)
        assertTrue(waiting.waiting(at(90)) && waiting.isBreak(at(90)) && waiting.isOpen(at(90)))
        val started = waiting.resume(at(90))
        assertFalse(started.waiting(at(91)))
        assertNull(started.periodDue(at(94)))
        assertEquals(at(95), started.periodDue(at(96)))
    }

    @Test fun theLastRoundWithoutABreakJustEnds() {
        val s = session(2).copy(countedFrom = at(31))
        assertNull(s.periodDue(at(60)))
        assertTrue(s.isExpired(at(60)))
    }

    @Test fun skippingWhilePausedLeavesTheNextPeriodWaiting() {
        val s = session().pause(at(10)).skip(at(10))
        assertTrue(s.waiting(at(10)) && s.isBreak(at(10)))
    }

    @Test fun theLongestBlockCountsTheLongBreaks() {
        val most = FocusSession.maxCycles(50, 10, 30)
        assertTrue(FocusSession.pomodoroMinutes(50, 10, most, 30) <= FocusSession.MAX_MINUTES)
        assertTrue(most < FocusSession.maxCycles(50, 10))
    }
}
