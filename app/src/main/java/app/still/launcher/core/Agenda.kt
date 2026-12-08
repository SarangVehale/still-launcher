package app.still.launcher.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** One occurrence of a calendar event. */
data class Event(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    /** A meeting link, when the event carries one. */
    val link: String? = null,
)

data class Day(val date: LocalDate, val events: List<Event>)

object Agenda {
    private val MEETING = Regex(
        """https://(?:[\w-]+\.)*(?:zoom\.us/(?:j|my|w)/|meet\.google\.com/|teams\.microsoft\.com/l/meetup-join/|""" +
            """teams\.live\.com/meet/|webex\.com/|meet\.jit\.si/|whereby\.com/)[^\s<>"')\]]*""",
        RegexOption.IGNORE_CASE,
    )

    fun meetingLink(vararg texts: String?): String? =
        texts.firstNotNullOfOrNull { text -> text?.let { MEETING.find(it)?.value?.trimEnd('.', ',', ';') } }

    /**
     * What is still to come, by day: finished events are dropped, one that started earlier is
     * listed under today, and the same meeting in two accounts appears once.
     */
    fun arrange(events: List<Event>, now: Long, zone: ZoneId): List<Day> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return events
            .mapNotNull { event ->
                // All-day events are stored as UTC midnights, the end one excluded.
                val at = if (event.allDay) ZoneOffset.UTC else zone
                val first = Instant.ofEpochMilli(event.begin).atZone(at).toLocalDate()
                val over = if (event.allDay) {
                    !Instant.ofEpochMilli(event.end).atZone(at).toLocalDate().isAfter(today)
                } else {
                    event.end <= now
                }
                if (over) null else maxOf(first, today) to event
            }
            // Of two copies, keep the one with a link.
            .sortedBy { (_, event) -> if (event.link == null) 1 else 0 }
            .fold(ArrayList<Pair<LocalDate, Event>>()) { kept, item ->
                if (kept.none { it.first == item.first && same(it.second, item.second) }) kept.add(item)
                kept
            }
            .groupBy({ it.first }, { it.second })
            .toSortedMap()
            .map { (date, list) ->
                Day(date, list.sortedWith(compareBy({ !it.allDay }, { it.begin }, { it.title })))
            }
    }

    /**
     * Same times, and one title is the start of the other, as when a copy carries a note. All-day
     * entries with one title are one entry for the day, however their date ranges differ.
     */
    private fun same(a: Event, b: Event): Boolean {
        if (a.allDay && b.allDay) return a.title.trim().equals(b.title.trim(), ignoreCase = true)
        if (a.begin != b.begin || a.end != b.end) return false
        val first = a.title.trim()
        val second = b.title.trim()
        return first.startsWith(second, ignoreCase = true) || second.startsWith(first, ignoreCase = true)
    }

    /** When the arranged list next changes by itself: an event ends, or the day does. */
    fun nextChange(events: List<Event>, now: Long, zone: ZoneId): Long {
        val midnight = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        return events.filter { !it.allDay }
            .flatMap { listOf(it.begin, it.end) }
            .filter { it > now }
            .fold(midnight) { soonest, time -> minOf(soonest, time) }
    }
}
