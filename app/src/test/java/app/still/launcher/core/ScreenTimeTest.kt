package app.still.launcher.core

import app.still.launcher.core.ScreenTime.Event
import app.still.launcher.core.ScreenTime.Kind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTimeTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 12, 8)

    private fun at(hour: Int, minute: Int = 0, day: LocalDate = date) =
        LocalDateTime.of(day, java.time.LocalTime.of(hour, minute)).toInstant(zone).toEpochMilli()

    private fun on(time: Long, pkg: String = "a", screen: String = "s") = Event(time, Kind.RESUME, pkg, screen)
    private fun off(time: Long, pkg: String = "a", screen: String = "s") = Event(time, Kind.PAUSE, pkg, screen)

    private fun days(vararg events: Event, now: Long = at(23), ignore: Set<String> = emptySet()) =
        ScreenTime.days(events.toList(), at(0, day = date.minusDays(1)), now, zone, ignore)

    @Test
    fun aStayIsSplitAtTheHour() {
        val day = days(on(at(9, 50)), off(at(10, 20))).getValue(date)
        assertEquals(600, day.hours[9])
        assertEquals(1200, day.hours[10])
        assertEquals(1800, day.apps["a"])
    }

    @Test
    fun aStayOverMidnightBelongsToBothDays() {
        val result = days(on(at(23, 30, date.minusDays(1))), off(at(0, 30)))
        assertEquals(1800, result.getValue(date.minusDays(1)).seconds)
        assertEquals(1800, result.getValue(date).seconds)
    }

    @Test
    fun movingBetweenScreensOfOneAppIsNotCountedTwice() {
        val day = days(
            on(at(9), screen = "one"), on(at(9, 5), screen = "two"),
            off(at(9, 5), screen = "one"), off(at(9, 10), screen = "two"),
        ).getValue(date)
        assertEquals(600, day.apps["a"])
    }

    @Test
    fun theScreenGoingOffEndsAStay() {
        val day = days(on(at(9)), Event(at(9, 2), Kind.OFF), off(at(11))).getValue(date)
        assertEquals(120, day.seconds)
    }

    @Test
    fun aStayThatWasNeverClosedDoesNotRunUntilTheScreenNextComesOn() {
        // The battery dies five minutes in, and the phone is charged the next morning.
        val result = days(
            on(at(9, day = date.minusDays(1))), on(at(9, 5, date.minusDays(1)), screen = "two"),
            Event(at(8), Kind.ON), on(at(8, 1), screen = "three"), off(at(8, 3), screen = "three"),
        )
        assertEquals(300, result.getValue(date.minusDays(1)).seconds)
        assertEquals(120, result.getValue(date).seconds)
    }

    @Test
    fun aStayStillGoingCountsUpToNowAndIgnoredAppsDoNotCount() {
        val result = days(on(at(9)), on(at(9), "launcher"), now = at(9, 3), ignore = setOf("launcher"))
        assertEquals(180, result.getValue(date).seconds)
        assertEquals(setOf("a"), result.getValue(date).apps.keys)
    }

    @Test
    fun aDayIsKeptAsALineAndReadBack() {
        val day = days(on(at(9)), off(at(9, 10))).getValue(date)
        val (read, back) = ScreenTime.decode(ScreenTime.encode(date, day))!!
        assertEquals(date, read)
        assertEquals(600, back.seconds)
        assertEquals(600, back.apps["a"])
        assertNull(ScreenTime.decode("junk"))
        assertNull(ScreenTime.decode("2026-12-08|1,2|a=1"))
    }

    @Test
    fun aLaterLookThatKnowsLessDoesNotReplaceADay() {
        val full = days(on(at(9)), off(at(10)))
        val partial = days(on(at(9, 30)), off(at(10)))
        assertEquals(3600, ScreenTime.merge(full, partial).getValue(date).seconds)
        assertEquals(3600, ScreenTime.merge(partial, full).getValue(date).seconds)
    }

    @Test
    fun appsAreRankedOverThePeriodAndUnderAMinuteIsLeftOut() {
        val kept = days(
            on(at(9)), off(at(9, 5)), on(at(10), "b"), off(at(10, 20), "b"),
            on(at(11), "c"), off(at(11) + 30_000, "c"),
        )
        val week = Period(Period.Span.WEEK, date)
        assertEquals(listOf("b" to 20, "a" to 5), ScreenTime.top(kept, week, 5))
        assertTrue(ScreenTime.top(kept, Period(Period.Span.DAY, date.plusDays(1)), 5).isEmpty())
    }
}
