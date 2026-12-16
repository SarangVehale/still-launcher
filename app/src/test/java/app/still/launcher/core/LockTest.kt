package app.still.launcher.core

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockTest {
    // 8 December 2026 is a Tuesday.
    private val tuesday = LocalDateTime.of(2026, 12, 8, 9, 30)

    @Test fun theNextRoutineStartIsInTheFuture() {
        val weekdays = Routine(true, 0b0111110, 9 * 60, 10 * 60)
        assertEquals(LocalDateTime.of(2026, 12, 9, 9, 0), weekdays.nextStart(tuesday))
        assertEquals(LocalDateTime.of(2026, 12, 8, 9, 0), weekdays.nextStart(tuesday.minusHours(1)))
        assertNull(weekdays.copy(enabled = false).nextStart(tuesday))
        assertNull(weekdays.copy(days = 0).nextStart(tuesday))
    }

    @Test fun aCustomPomodoroEndsAfterItsLastFocusPeriod() {
        val session = FocusSession.pomodoro(0, work = 50, rest = 10, cycles = 3)
        assertEquals(170 * FocusSession.MINUTE, session.endAt)
        assertEquals(FocusSession.MAX_MINUTES, FocusSession.pomodoroMinutes(90, 30, 8))
    }

    @Test fun onlyAsManyRoundsAreOfferedAsFitInTheLongestBlock() {
        assertEquals(12, FocusSession.maxCycles(work = 50, rest = 10))
        assertEquals(15, FocusSession.maxCycles(work = 25, rest = 5))
        for (work in listOf(10, 25, 40, 50, 90)) for (rest in listOf(3, 10, 30, 55)) {
            val most = FocusSession.maxCycles(work, rest)
            val session = FocusSession.pomodoro(0, work, rest, most)
            assertEquals("$work/$rest", most, session.rounds)
            // It ends at the end of a focus time, not part way through one or on a break.
            assertEquals("$work/$rest", most * (work + rest) - rest, (session.endAt / FocusSession.MINUTE).toInt())
        }
    }

    @Test fun everySoundMakesNoiseAndSilenceAtZeroVolume() {
        for (sound in Sound.entries - Sound.OFF - Sound.STREAM) {
            val out = ShortArray(22_050)
            Noise(sound, 22_050).fill(out, 1f)
            assertTrue("$sound", out.any { it > 200 } && out.any { it < -200 })
            Noise(sound, 22_050).fill(out, 0f)
            assertTrue("$sound", out.all { it.toInt() == 0 })
        }
    }
}
