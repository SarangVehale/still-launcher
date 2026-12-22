package app.still.launcher.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

/**
 * What a block was for, as the person named it ("Thesis", "Email"): focused minutes by day and
 * label, kept apart from the hour-by-hour history, which says nothing of what the time was for.
 * Stored as "2026-12-08<tab>25<tab>Thesis".
 */
object Labels {
    const val MAX_ENTRIES = 1500
    const val MAX_SAVED = 12
    const val NAME_LENGTH = 24

    fun clean(raw: String): String = raw.filterNot { it.isISOControl() }
        .replace(Regex("\\s+"), " ").trim().take(NAME_LENGTH)

    fun validName(name: String) = name.length <= NAME_LENGTH && name.none { it.isISOControl() }

    fun decode(lines: List<String>): Map<Pair<LocalDate, String>, Int> = buildMap {
        for (line in lines) {
            val parts = line.split('\t', limit = 3)
            if (parts.size != 3) continue
            val minutes = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: continue
            val label = parts[2].takeIf { it.isNotEmpty() && validName(it) } ?: continue
            val day = try {
                LocalDate.parse(parts[0])
            } catch (e: DateTimeParseException) {
                continue
            }
            put(day to label, minutes)
        }
    }

    fun encode(entries: Map<Pair<LocalDate, String>, Int>): List<String> =
        entries.entries.sortedWith(compareBy({ it.key.first }, { it.key.second })).takeLast(MAX_ENTRIES)
            .map { "${it.key.first}\t${it.value}\t${it.key.second}" }

    /** Adds the minutes in [hours], which were focused on [label], to the days they fall on. */
    fun add(
        entries: Map<Pair<LocalDate, String>, Int>,
        label: String,
        hours: Map<LocalDateTime, Int>,
    ): Map<Pair<LocalDate, String>, Int> {
        if (label.isEmpty() || hours.isEmpty()) return entries
        val out = HashMap(entries)
        for ((hour, minutes) in hours) {
            val key = hour.toLocalDate() to label
            out[key] = (out[key] ?: 0) + minutes
        }
        return out
    }

    /** Each label's minutes in the period, the most first; none for a period without labels. */
    fun during(entries: Map<Pair<LocalDate, String>, Int>, period: Period): List<Pair<String, Int>> =
        entries.entries.filter { it.key.first in period }
            .groupBy({ it.key.second }, { it.value })
            .map { (label, minutes) -> label to minutes.sum() }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
}
