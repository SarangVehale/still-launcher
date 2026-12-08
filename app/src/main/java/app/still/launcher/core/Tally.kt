package app.still.launcher.core

import java.time.LocalDate

/**
 * Small daily counts for the statistics: blocks finished, blocks ended early and apps
 * turned away. Stored as "2026-12-08 stop com.example=3".
 */
object Tally {
    const val DONE = "done"
    const val LEFT = "left"
    private const val STOP = "stop "
    const val MAX_ENTRIES = 2000

    fun stop(packageName: String) = STOP + packageName

    fun decode(lines: List<String>): Map<String, Int> = buildMap {
        for (line in lines) {
            val count = line.substringAfterLast('=', "").toIntOrNull() ?: continue
            put(line.substringBeforeLast('='), count)
        }
    }

    /** The lines with one more of [what] on [day]; the oldest days are dropped first. */
    fun add(lines: List<String>, day: LocalDate, what: String): List<String> {
        val counts = HashMap(decode(lines))
        val key = "$day $what"
        counts[key] = (counts[key] ?: 0) + 1
        return counts.entries.sortedBy { it.key }.takeLast(MAX_ENTRIES).map { "${it.key}=${it.value}" }
    }

    /** The counts for the days in [period] only. */
    fun during(counts: Map<String, Int>, period: Period): Map<String, Int> = counts.filterKeys {
        val day = runCatching { LocalDate.parse(it.substringBefore(' ')) }.getOrNull()
        day != null && day in period
    }

    fun total(counts: Map<String, Int>, what: String) =
        counts.entries.sumOf { if (it.key.substringAfter(' ') == what) it.value else 0 }

    /** Apps turned away, most often first. */
    fun stopped(counts: Map<String, Int>): List<Pair<String, Int>> = counts.entries
        .filter { it.key.substringAfter(' ').startsWith(STOP) }
        .groupingBy { it.key.substringAfter(' ').removePrefix(STOP) }
        .fold(0) { sum, entry -> sum + entry.value }
        .entries.sortedByDescending { it.value }
        .map { it.key to it.value }
}
