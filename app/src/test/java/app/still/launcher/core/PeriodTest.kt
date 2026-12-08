package app.still.launcher.core

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodTest {
    // A Tuesday.
    private val today = LocalDate.of(2026, 12, 8)
    private fun period(span: Period.Span, day: LocalDate = today) = Period(span, day)

    private val days = mapOf(
        LocalDate.of(2026, 12, 6) to 10, // Sunday of the week before
        LocalDate.of(2026, 12, 7) to 20,
        LocalDate.of(2026, 12, 8) to 40,
        LocalDate.of(2026, 11, 30) to 5,
        LocalDate.of(2025, 12, 8) to 99,
    )

    @Test fun edges() {
        assertEquals(LocalDate.of(2026, 12, 7), period(Period.Span.WEEK).first)
        assertEquals(LocalDate.of(2026, 12, 13), period(Period.Span.WEEK).last)
        assertEquals(LocalDate.of(2026, 12, 31), period(Period.Span.MONTH).last)
        assertEquals(LocalDate.of(2026, 1, 1), period(Period.Span.YEAR).first)
    }

    @Test fun totalsStayInsideThePeriod() {
        assertEquals(40, period(Period.Span.DAY).minutes(days))
        assertEquals(60, period(Period.Span.WEEK).minutes(days))
        assertEquals(70, period(Period.Span.MONTH).minutes(days))
        assertEquals(75, period(Period.Span.YEAR).minutes(days))
        assertEquals(30, period(Period.Span.WEEK).average(days))
        assertEquals(0, period(Period.Span.DAY, today.minusDays(3)).average(days))
    }

    @Test fun bars() {
        val hours = mapOf(today.atTime(9, 0) to 25, today.atTime(14, 0) to 15)
        assertEquals(25, period(Period.Span.DAY).bars(hours, days)[9])
        assertArrayEquals(intArrayOf(20, 40, 0, 0, 0, 0, 0), period(Period.Span.WEEK).bars(hours, days))
        assertEquals(31, period(Period.Span.MONTH).bars(hours, days).size)
        assertEquals(70, period(Period.Span.YEAR).bars(hours, days)[11])
        val now = LocalDateTime.of(today, java.time.LocalTime.of(14, 30))
        assertEquals(14, period(Period.Span.DAY).barOf(now))
        assertEquals(1, period(Period.Span.WEEK).barOf(now))
        assertEquals(-1, period(Period.Span.WEEK, today.minusWeeks(1)).barOf(now))
    }

    @Test fun steppingStopsAtToday() {
        assertEquals(today, period(Period.Span.MONTH).shifted(1, today).anchor)
        assertEquals(LocalDate.of(2026, 11, 8), period(Period.Span.MONTH).shifted(-1, today).anchor)
        assertEquals(today, period(Period.Span.WEEK, today.minusDays(3)).shifted(1, today).anchor)
    }

    @Test fun tallyForAPeriod() {
        var lines = emptyList<String>()
        lines = Tally.add(lines, today, Tally.DONE)
        lines = Tally.add(lines, today.minusDays(1), Tally.stop("com.example.video"))
        lines = Tally.add(lines, today.minusDays(40), Tally.DONE)
        val week = Tally.during(Tally.decode(lines), period(Period.Span.WEEK))
        assertEquals(1, Tally.total(week, Tally.DONE))
        assertEquals(listOf("com.example.video" to 1), Tally.stopped(week))
        assertEquals(2, Tally.total(Tally.decode(lines), Tally.DONE))
    }

    @Test fun progressFollowsTheCurrentPeriod() {
        val plain = FocusSession.start(0, 60)
        assertEquals(0.25f, plain.progress(15 * FocusSession.MINUTE), 0.001f)
        assertEquals(1f, plain.progress(90 * FocusSession.MINUTE), 0.001f)
        val tomato = FocusSession(0, 55 * FocusSession.MINUTE, work = 25, rest = 5)
        assertEquals(0.2f, tomato.progress(5 * FocusSession.MINUTE), 0.001f)
        assertEquals(0.4f, tomato.progress(27 * FocusSession.MINUTE), 0.001f)
    }
}
