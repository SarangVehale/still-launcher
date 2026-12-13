package app.still.launcher.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Time in front, per app and per hour, worked out from Android's usage events. Android keeps
 * those for only a few days, so each day's figures are kept here to build up the longer views.
 */
object ScreenTime {
    /** [ON]: the screen came on, or the phone started. */
    enum class Kind { RESUME, PAUSE, OFF, ON }

    /** [activity] tells apart the screens of one app, which hand over to each other. */
    class Event(val time: Long, val kind: Kind, val packageName: String = "", val activity: String = "")

    /** Seconds in each hour of one day, and in each app over the day. */
    class Day(val hours: IntArray = IntArray(24), val apps: MutableMap<String, Int> = mutableMapOf()) {
        val seconds get() = hours.sum()
    }

    const val MAX_APPS = 40
    const val MAX_DAYS = 400
    private const val GRACE_MS = 10_000L

    /**
     * The days between [from] and [now], from events in any order. An app counts while any of
     * its screens is in front; the screen going off ends every stay, and one still going counts
     * up to [now]. Packages in [ignore] are left out altogether.
     *
     * A phone that dies records no end. So a stay still open when the screen comes on again
     * ends at the last thing known to have happened before that.
     */
    fun days(events: List<Event>, from: Long, now: Long, zone: ZoneId, ignore: Set<String>): Map<LocalDate, Day> {
        val days = mutableMapOf<LocalDate, Day>()
        val open = mutableMapOf<String, MutableSet<String>>()
        val since = mutableMapOf<String, Long>()

        fun close(packageName: String, at: Long) {
            val began = since.remove(packageName) ?: return
            if (packageName !in ignore) add(days, packageName, maxOf(began, from), minOf(at, now), zone)
        }

        var last = from
        for (event in events.sortedBy { it.time }) {
            when (event.kind) {
                Kind.RESUME -> {
                    val screens = open.getOrPut(event.packageName) { mutableSetOf() }
                    if (screens.isEmpty()) since[event.packageName] = event.time
                    screens += event.activity
                }
                Kind.PAUSE -> {
                    val screens = open[event.packageName] ?: continue
                    if (screens.remove(event.activity) && screens.isEmpty()) close(event.packageName, event.time)
                }
                Kind.OFF -> {
                    since.keys.toList().forEach { close(it, event.time) }
                    open.clear()
                }
                // An app can come forward a moment before the screen is reported on, as an alarm does.
                Kind.ON -> since.filterValues { event.time - it > GRACE_MS }.keys.toList().forEach {
                    close(it, last)
                    open.remove(it)
                }
            }
            last = event.time
        }
        since.keys.toList().forEach { close(it, now) }
        return days
    }

    /** Adds one stay, cut at each hour so that it lands in the right hours and days. */
    private fun add(days: MutableMap<LocalDate, Day>, packageName: String, from: Long, to: Long, zone: ZoneId) {
        var start = from
        while (start < to) {
            val local = Instant.ofEpochMilli(start).atZone(zone)
            val nextHour = local.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val end = minOf(to, nextHour)
            // Rounded, so that many short stays neither vanish nor inflate.
            val seconds = ((end - start + 500) / 1000).toInt()
            val day = days.getOrPut(local.toLocalDate()) { Day() }
            day.hours[local.hour] += seconds
            day.apps.merge(packageName, seconds, Int::plus)
            start = end
        }
    }

    /**
     * Keeps whichever reading of a day saw more: Android drops old events bit by bit, so a
     * later look at the same day can only know less about it.
     */
    fun merge(kept: Map<LocalDate, Day>, fresh: Map<LocalDate, Day>): Map<LocalDate, Day> {
        val all = kept.toMutableMap()
        for ((date, day) in fresh) {
            if (day.seconds >= (all[date]?.seconds ?: 0)) all[date] = day
        }
        return all.entries.sortedByDescending { it.key }.take(MAX_DAYS).associate { it.key to it.value }
    }

    // --- One line a day: "date|hour seconds|package=seconds,..." ---

    fun encode(date: LocalDate, day: Day): String =
        "$date|${day.hours.joinToString(",")}|" +
            day.apps.entries.sortedByDescending { it.value }.take(MAX_APPS).joinToString(",") { "${it.key}=${it.value}" }

    fun decode(line: String): Pair<LocalDate, Day>? {
        val parts = line.split('|')
        if (parts.size != 3) return null
        val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return null
        val hours = parts[1].split(',').map { it.toIntOrNull() ?: return null }
        if (hours.size != 24) return null
        val apps = parts[2].split(',').filter { it.isNotEmpty() }.associate {
            it.substringBefore('=') to (it.substringAfter('=').toIntOrNull() ?: return null)
        }
        return date to Day(hours.toIntArray(), apps.toMutableMap())
    }

    // --- What the charts ask for ---

    fun minutesByDay(days: Map<LocalDate, Day>): Map<LocalDate, Int> = days.mapValues { it.value.seconds / 60 }

    fun minutesByHour(days: Map<LocalDate, Day>): Map<LocalDateTime, Int> = buildMap {
        for ((date, day) in days) day.hours.forEachIndexed { hour, seconds ->
            if (seconds > 0) put(date.atTime(hour, 0), seconds / 60)
        }
    }

    /** The apps used in [period], longest first, with their minutes; under a minute is left out. */
    fun top(days: Map<LocalDate, Day>, period: Period, limit: Int): List<Pair<String, Int>> {
        val sums = mutableMapOf<String, Int>()
        for ((date, day) in days) if (date in period) {
            for ((name, seconds) in day.apps) sums.merge(name, seconds, Int::plus)
        }
        return sums.entries.filter { it.value >= 60 }.sortedByDescending { it.value }.take(limit)
            .map { it.key to it.value / 60 }
    }
}
