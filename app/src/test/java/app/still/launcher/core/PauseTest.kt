package app.still.launcher.core

import app.still.launcher.core.FocusSession.Companion.MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseTest {
    private val start = 1_000_000L
    private val plain = FocusSession.start(start, 45)
    private val rounds = FocusSession.pomodoro(start)

    private fun at(minutes: Int) = start + minutes * MINUTE

    private fun minutes(spans: List<LongRange>) = spans.sumOf { it.last + 1 - it.first } / MINUTE

    @Test
    fun theClockStandsStillDuringAPause() {
        val paused = plain.pause(at(10))
        assertEquals(35 * MINUTE, paused.remaining(at(10)))
        assertEquals(35 * MINUTE, paused.remaining(at(600)))
        assertFalse(paused.isExpired(at(600)))
        val resumed = paused.resume(at(30))
        assertEquals(35 * MINUTE, resumed.remaining(at(30)))
        assertEquals(at(65), resumed.endAt)
    }

    @Test
    fun focusIsCountedOnceAndThePauseNotAtAll() {
        val before = minutes(plain.focused(at(10)))
        val resumed = plain.pause(at(10)).resume(at(30))
        assertEquals(10, before)
        assertEquals(35, minutes(resumed.focused(resumed.endAt)))
        assertEquals(0, minutes(plain.pause(at(10)).focused(at(100))))
    }

    @Test
    fun aPauseOpensThePhoneOnlyWhenSetTo() {
        assertFalse(plain.pause(at(1)).isOpen(at(5)))
        assertTrue(plain.copy(openWhenPaused = true).pause(at(1)).isOpen(at(5)))
        assertFalse(plain.isOpen(at(5)))
    }

    @Test
    fun aBreakCanBeSkippedAndWorkCannot() {
        assertTrue(rounds.isBreak(at(27)))
        val skipped = rounds.skip(at(27))
        assertFalse(skipped.isBreak(at(27)))
        assertEquals(25 * MINUTE, skipped.periodRemaining(at(27)))
        assertEquals(2, skipped.round(at(27)))
        // Skipping a focus time goes to its break, and counts none of the time left out.
        val early = rounds.copy(countedFrom = at(10)).skip(at(10))
        assertTrue(early.isBreak(at(10)))
        assertEquals(0, minutes(early.focused(at(10))))
        assertEquals(plain, plain.skip(at(10)))
    }

    @Test
    fun aRoundCanStartAgain() {
        val again = rounds.pause(at(10)).restartPeriod(at(12))
        assertEquals(25 * MINUTE, again.periodRemaining(at(12)))
        assertTrue(again.paused)
        assertEquals(45 * MINUTE, plain.restartPeriod(at(20)).remaining(at(20)))
    }

    @Test
    fun roundsAreNumbered() {
        assertEquals(4, rounds.rounds)
        assertEquals(1, rounds.round(at(0)))
        assertEquals(2, rounds.round(at(31)))
        assertEquals(0, plain.rounds)
    }

    @Test
    fun aFocusTimeIsDueOnceABreakRunsOut() {
        assertEquals(null, rounds.periodDue(at(24)))
        assertEquals(at(25), rounds.periodDue(at(31)))
        val waiting = rounds.pause(at(30))
        assertFalse(waiting.isBreak(at(90)))
        assertEquals(25 * MINUTE, waiting.periodRemaining(at(90)))
        assertEquals(null, waiting.resume(at(40)).periodDue(at(41)))
        assertEquals(at(65), waiting.resume(at(40)).periodDue(at(71)))
        assertEquals(null, plain.periodDue(at(31)))
    }
}
