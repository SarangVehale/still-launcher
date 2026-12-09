package app.still.launcher.core

/**
 * The arithmetic behind the pause before a distracting app opens: how long to wait, how much
 * of the app was used today, how often it was opened, and the reasons you gave.
 */
object Friction {
    /** Daily limits in minutes; zero is off. */
    val LIMIT_CHOICES = listOf(0, 10, 15, 20, 30, 45, 60, 90, 120)

    const val MIN_REASON = 3
    const val MAX_REASON = 120
    const val MAX_REASONS = 200

    private const val BASE = 5
    private const val STEP = 5
    private const val CAP = 45
    private const val OVER = 30
    private const val OVER_STEP = 10
    private const val OVER_CAP = 120

    /**
     * Seconds to wait. [opens] is how often the app was opened today before this time. Each
     * open adds a few seconds when [rising]; past the daily limit the wait starts higher.
     */
    fun delay(opens: Int, rising: Boolean, overLimit: Boolean): Int {
        val times = if (rising) opens.coerceAtLeast(0) else 0
        return if (overLimit) (OVER + OVER_STEP * times).coerceAtMost(OVER_CAP)
        else (BASE + STEP * times).coerceAtMost(CAP)
    }

    enum class Edge { START, STOP }

    class Event(val time: Long, val edge: Edge, val packageName: String)

    /**
     * Milliseconds [packageName] was in front between [from] and [now]. A stay that began before
     * [from] counts from [from]; one still going counts up to [now].
     */
    fun foreground(events: List<Event>, packageName: String, from: Long, now: Long): Long {
        var total = 0L
        var began: Long? = null
        var first = true
        for (event in events.filter { it.packageName == packageName }.sortedBy { it.time }) {
            val time = event.time.coerceIn(from, now)
            when (event.edge) {
                Edge.START -> if (began == null) began = time
                Edge.STOP -> {
                    val start = began ?: if (first) from else null
                    if (start != null) total += (time - start).coerceAtLeast(0)
                    began = null
                }
            }
            first = false
        }
        began?.let { total += (now - it).coerceAtLeast(0) }
        return total
    }

    // --- Opens today: "key<TAB>day<TAB>count" ---

    fun opensOn(lines: List<String>, key: String, day: String): Int =
        lines.firstNotNullOfOrNull { line ->
            val parts = line.split('\t')
            if (parts.size == 3 && parts[0] == key && parts[1] == day) parts[2].toIntOrNull() else null
        } ?: 0

    /** Adds one open, forgetting every other day. */
    fun withOpen(lines: List<String>, key: String, day: String): List<String> {
        val today = lines.filter { it.split('\t').getOrNull(1) == day }
        val count = opensOn(today, key, day) + 1
        return today.filterNot { it.startsWith("$key\t") } + "$key\t$day\t$count"
    }

    // --- Reasons: "millis<TAB>key<TAB>text" ---

    class Reason(val time: Long, val key: String, val text: String)

    fun valid(text: String) = clean(text).length >= MIN_REASON

    fun clean(text: String) = text.replace(Regex("\\s+"), " ").trim().take(MAX_REASON)

    fun withReason(lines: List<String>, reason: Reason): List<String> =
        (lines + "${reason.time}\t${reason.key}\t${clean(reason.text)}").takeLast(MAX_REASONS)

    fun reasons(lines: List<String>): List<Reason> = lines.mapNotNull { line ->
        val parts = line.split('\t', limit = 3)
        val time = parts.getOrNull(0)?.toLongOrNull()
        if (parts.size == 3 && time != null && parts[2].isNotBlank()) Reason(time, parts[1], parts[2]) else null
    }
}
