package app.still.launcher.core

import app.still.launcher.core.Friction.Edge
import app.still.launcher.core.Friction.Event
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class FrictionTest {
    @Test
    fun theWaitGrowsWithEachOpenUpToACap() {
        assertEquals(5, Friction.delay(0, rising = true, overLimit = false))
        assertEquals(10, Friction.delay(1, rising = true, overLimit = false))
        assertEquals(45, Friction.delay(50, rising = true, overLimit = false))
    }

    @Test
    fun theWaitStaysFlatWhenRisingIsOff() {
        assertEquals(5, Friction.delay(9, rising = false, overLimit = false))
        assertEquals(30, Friction.delay(9, rising = false, overLimit = true))
    }

    @Test
    fun pastTheLimitTheWaitStartsHigherAndStillCaps() {
        assertEquals(30, Friction.delay(0, rising = true, overLimit = true))
        assertEquals(50, Friction.delay(2, rising = true, overLimit = true))
        assertEquals(120, Friction.delay(99, rising = true, overLimit = true))
    }

    private fun ev(time: Long, edge: Edge, pkg: String = "a") = Event(time, edge, pkg)

    @Test
    fun foregroundAddsEachStay() {
        val events = listOf(ev(100, Edge.START), ev(200, Edge.STOP), ev(300, Edge.START), ev(450, Edge.STOP))
        assertEquals(250L, Friction.foreground(events, "a", 0, 1000))
    }

    @Test
    fun aStayStillGoingCountsUpToNow() {
        assertEquals(400L, Friction.foreground(listOf(ev(600, Edge.START)), "a", 0, 1000))
    }

    @Test
    fun aStayFromBeforeMidnightCountsFromMidnight() {
        assertEquals(150L, Friction.foreground(listOf(ev(150, Edge.STOP)), "a", 0, 1000))
        assertEquals(50L, Friction.foreground(listOf(ev(250, Edge.STOP)), "a", 200, 1000))
    }

    @Test
    fun otherAppsAndStrayStopsAreIgnored() {
        val events = listOf(ev(10, Edge.START, "b"), ev(20, Edge.STOP, "b"), ev(100, Edge.START), ev(200, Edge.STOP), ev(210, Edge.STOP))
        assertEquals(100L, Friction.foreground(events, "a", 0, 1000))
    }

    @Test
    fun opensAreCountedPerAppAndForgottenTheNextDay() {
        var lines = emptyList<String>()
        lines = Friction.withOpen(lines, "k1", "2026-12-09")
        lines = Friction.withOpen(lines, "k1", "2026-12-09")
        lines = Friction.withOpen(lines, "k2", "2026-12-09")
        assertEquals(2, Friction.opensOn(lines, "k1", "2026-12-09"))
        assertEquals(1, Friction.opensOn(lines, "k2", "2026-12-09"))
        lines = Friction.withOpen(lines, "k1", "2026-12-10")
        assertEquals(1, Friction.opensOn(lines, "k1", "2026-12-10"))
        assertEquals(0, Friction.opensOn(lines, "k2", "2026-12-10"))
        assertEquals(1, lines.size)
    }

    @Test
    fun aReasonNeedsAFewLettersAndIsTidied() {
        assertFalse(Friction.valid("  a "))
        assertTrue(Friction.valid("a video"))
        assertEquals("one two", Friction.clean("one\t\ntwo "))
        assertEquals(Friction.MAX_REASON, Friction.clean("x".repeat(500)).length)
    }

    @Test
    fun reasonsRoundTripAndAreCapped() {
        var lines = emptyList<String>()
        repeat(Friction.MAX_REASONS + 5) { lines = Friction.withReason(lines, Friction.Reason(it.toLong(), "k", "why $it\tx")) }
        val back = Friction.reasons(lines)
        assertEquals(Friction.MAX_REASONS, back.size)
        assertEquals("why 204 x", back.last().text)
        assertTrue(Friction.reasons(listOf("junk", "x\tk\ttext")).isEmpty())
    }
}
