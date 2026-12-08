package app.still.launcher.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** How a running session can be left early. */
enum class ExitRule { PARACHUTE, FREE }

/**
 * A session that starts by itself. [days] has bit 0 for Sunday to bit 6 for Saturday, naming
 * the day the window starts; [start] and [end] are minutes after midnight, and an [end] before
 * [start] runs into the next day.
 */
data class Routine(val enabled: Boolean, val days: Int, val start: Int, val end: Int) {
    fun onDay(index: Int) = days and (1 shl index) != 0
    fun toggled(index: Int) = copy(days = days xor (1 shl index))

    /** The window containing [now], or null. */
    fun window(now: LocalDateTime): Pair<LocalDateTime, LocalDateTime>? {
        if (!enabled || start == end) return null
        // Yesterday's window can still be open if it crosses midnight.
        for (back in 0L..1L) {
            val day = now.toLocalDate().minusDays(back)
            if (!onDay(day.dayOfWeek.value % 7)) continue
            val from = day.atStartOfDay().plusMinutes(start.toLong())
            val to = (if (end > start) day else day.plusDays(1)).atStartOfDay().plusMinutes(end.toLong())
            if (!now.isBefore(from) && now.isBefore(to)) return from to to
        }
        return null
    }

    /** The next time after [now] that this routine starts, or null if it never does. */
    fun nextStart(now: LocalDateTime): LocalDateTime? {
        if (!enabled || start == end) return null
        return (0L..7L).asSequence()
            .map { now.toLocalDate().plusDays(it) }
            .filter { onDay(it.dayOfWeek.value % 7) }
            .map { it.atStartOfDay().plusMinutes(start.toLong()) }
            .firstOrNull { it.isAfter(now) }
    }

    fun encode() = "${if (enabled) 1 else 0},$days,$start,$end"

    companion object {
        /** Weekdays, 09:00 to 10:00, off. */
        val DEFAULT = Routine(false, 0b0111110, 9 * 60, 10 * 60)

        fun decode(text: String): Routine? {
            val parts = text.split(',').map { it.toIntOrNull() ?: return null }
            if (parts.size != 4) return null
            val (on, days, start, end) = parts
            if (on !in 0..1 || days !in 0..127 || start !in 0..1439 || end !in 0..1439) return null
            return Routine(on == 1, days, start, end)
        }
    }
}

/** Focused minutes per clock hour, the only history kept. Stored as "2026-12-08 14=25". */
object History {
    /** A day with at least this much focus adds a brick to the tower. */
    const val BRICK_MINUTES = 5
    const val MAX_ENTRIES = 4000

    fun decode(lines: List<String>): Map<LocalDateTime, Int> = buildMap {
        for (line in lines) {
            val minutes = line.substringAfter('=', "").toIntOrNull() ?: continue
            val hour = try {
                LocalDateTime.parse(line.substringBefore('=').replace(' ', 'T') + ":00")
            } catch (e: DateTimeParseException) {
                continue
            }
            put(hour, minutes)
        }
    }

    fun encode(hours: Map<LocalDateTime, Int>): List<String> =
        hours.entries.sortedBy { it.key }.takeLast(MAX_ENTRIES)
            .map { "${it.key.toString().take(13).replace('T', ' ')}=${it.value}" }

    /** Adds the whole minutes in [spans] to the hours they fall in. */
    fun add(hours: Map<LocalDateTime, Int>, spans: List<LongRange>, zone: ZoneId): Map<LocalDateTime, Int> {
        val out = HashMap(hours)
        for (span in spans) {
            if (span.isEmpty()) continue
            val minutes = (span.last + 1 - span.first) / FocusSession.MINUTE
            for (i in 0 until minutes) {
                val at = Instant.ofEpochMilli(span.first + i * FocusSession.MINUTE).atZone(zone)
                val hour = at.toLocalDateTime().withMinute(0).withSecond(0).withNano(0)
                out[hour] = (out[hour] ?: 0) + 1
            }
        }
        return out
    }

    fun byDay(hours: Map<LocalDateTime, Int>): Map<LocalDate, Int> =
        hours.entries.groupingBy { it.key.toLocalDate() }.fold(0) { sum, entry -> sum + entry.value }

    private fun brick(days: Map<LocalDate, Int>, day: LocalDate) = (days[day] ?: 0) >= BRICK_MINUTES

    /** Days in a row up to today. Today does not break the run until it is over. */
    fun streak(days: Map<LocalDate, Int>, today: LocalDate): Int {
        var day = if (brick(days, today)) today else today.minusDays(1)
        var count = 0
        while (brick(days, day)) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun tallest(days: Map<LocalDate, Int>): Int {
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in days.keys.filter { brick(days, it) }.sorted()) {
            run = if (previous?.plusDays(1) == day) run + 1 else 1
            previous = day
            best = maxOf(best, run)
        }
        return best
    }
}

/**
 * Parachutes are early exits. Everyone starts with [START]; each full week of an unbroken
 * tower adds one, up to [MAX]. Nothing is sold.
 */
data class Parachutes(val count: Int, val weeksRewarded: Int) {
    fun earn(streak: Int): Parachutes {
        val weeks = streak / 7
        val gained = (weeks - weeksRewarded).coerceAtLeast(0)
        return Parachutes((count + gained).coerceAtMost(MAX), weeks)
    }

    /** One more or fewer by hand, kept between none and [MAX]. */
    fun adjusted(by: Int) = copy(count = (count + by).coerceIn(0, MAX))

    companion object {
        const val START = 3
        const val MAX = 99
    }
}
