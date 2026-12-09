package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class AgendaTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 8)

    private fun at(day: Int, hour: Int) =
        today.plusDays(day.toLong()).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun allDay(day: Int) = today.plusDays(day.toLong()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun event(title: String, day: Int, hour: Int, link: String? = null) =
        Event(1, title, at(day, hour), at(day, hour + 1), false, link)

    @Test
    fun dropsFinishedEventsAndGroupsByDay() {
        val days = Agenda.arrange(
            listOf(event("Later", 1, 9), event("Done", 0, 8), event("Next", 0, 20)),
            at(0, 12), zone,
        )
        assertEquals(listOf(today, today.plusDays(1)), days.map { it.date })
        assertEquals(listOf("Next"), days[0].events.map { it.title })
    }

    @Test
    fun allDayEventsFollowTheirOwnDates() {
        val yesterday = Event(1, "Over", allDay(-1), allDay(0), true)
        val running = Event(2, "Conference", allDay(-1), allDay(2), true)
        val days = Agenda.arrange(listOf(event("Call", 0, 20), yesterday, running), at(0, 12), zone)
        assertEquals(listOf("Conference", "Call"), days.single().events.map { it.title })
    }

    @Test
    fun theSameMeetingTwiceKeepsTheCopyWithALink() {
        val link = "https://us04web.zoom.us/j/123?pwd=abc"
        val days = Agenda.arrange(listOf(event("Sync", 0, 20), event("Sync", 0, 20, link)), at(0, 12), zone)
        assertEquals(listOf(link), days.single().events.map { it.link })
    }

    @Test
    fun aCopyWithALongerTitleIsTheSameMeeting() {
        val days = Agenda.arrange(
            listOf(event("Sync", 0, 20), event("Sync (daily Zoom)", 0, 20, "https://zoom.us/j/1"), event("Lunch", 0, 20)),
            at(0, 12), zone,
        )
        assertEquals(listOf("Lunch", "Sync (daily Zoom)"), days.single().events.map { it.title })
    }

    @Test
    fun overlappingAllDayCopiesShowOnce() {
        val days = Agenda.arrange(
            listOf(Event(1, "Japan ALT", allDay(-3), allDay(1), true), Event(2, "Japan ALT", allDay(0), allDay(1), true)),
            at(0, 12), zone,
        )
        assertEquals(listOf("Japan ALT"), days.single().events.map { it.title })
    }

    @Test
    fun findsMeetingLinksOnly() {
        assertEquals(
            "https://meet.google.com/abc-defg-hij",
            Agenda.meetingLink("Room 4", "Join: https://meet.google.com/abc-defg-hij."),
        )
        assertNull(Agenda.meetingLink("https://example.com/agenda", null))
    }

    @Test
    fun changesNextWhenAnEventStartsOrEnds() {
        assertEquals(at(0, 20), Agenda.nextChange(listOf(event("Next", 0, 20)), at(0, 12), zone))
        assertEquals(at(1, 0), Agenda.nextChange(emptyList(), at(0, 12), zone))
    }

    @Test
    fun meetingLinkIgnoresLookalikesAndOtherSchemes() {
        for (text in listOf(
            "http://zoom.us/j/1", "https://zoom.us.evil.example/j/1", "https://evil.example/zoom.us/j/1",
            "https://zoom.us@evil.example/j/1", "javascript:alert(1)", "intent://zoom.us/j/1#Intent;end",
            "file:///sdcard/meet.google.com/",
        )) assertNull(text, Agenda.meetingLink(text))
    }
}
