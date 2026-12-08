package app.still.launcher.core

/**
 * A focus session is a few numbers. Nothing runs while the launcher is hidden: its state is
 * worked out from the clock the next time it is read.
 *
 * With [work] and [rest] above zero the session alternates between them (Pomodoro) and the
 * launcher is open during the rests.
 */
data class FocusSession(val startAt: Long, val endAt: Long, val work: Int = 0, val rest: Int = 0) {
    val pomodoro get() = work > 0 && rest > 0

    fun isExpired(now: Long) = now >= endAt
    fun remaining(now: Long) = (endAt - now).coerceAtLeast(0L)

    private fun phase(now: Long) = (now - startAt).coerceAtLeast(0L) % ((work + rest) * MINUTE)

    fun isBreak(now: Long) = pomodoro && !isExpired(now) && phase(now) >= work * MINUTE

    /** Time left in the current work or rest period; the whole remainder without Pomodoro. */
    fun periodRemaining(now: Long): Long {
        if (!pomodoro) return remaining(now)
        val p = phase(now)
        val left = if (p < work * MINUTE) work * MINUTE - p else (work + rest) * MINUTE - p
        return left.coerceAtMost(remaining(now))
    }

    /** How much of the current work or rest period has passed, from 0 to 1. */
    fun progress(now: Long): Float {
        val length = when {
            !pomodoro -> endAt - startAt
            isBreak(now) -> rest * MINUTE
            else -> work * MINUTE
        }
        if (length <= 0) return 0f
        return (1f - periodRemaining(now).toFloat() / length).coerceIn(0f, 1f)
    }

    /** The stretches up to [until] that count as focused time: rests are left out. */
    fun focused(until: Long): List<LongRange> {
        // Versions before 1.3.0 stored an end of 0 for a session with no limit.
        if (endAt <= startAt) return emptyList()
        val end = until.coerceIn(startAt, endAt)
        if (!pomodoro) return listOf(startAt until end)
        val cycle = (work + rest) * MINUTE
        return (startAt until end step cycle).map { it until minOf(it + work * MINUTE, end) }
    }

    fun extended(minutes: Int) = copy(endAt = endAt + minutes * MINUTE)

    companion object {
        const val MINUTE = 60_000L
        const val MAX_MINUTES = 12 * 60
        const val POMODORO_WORK = 25
        const val POMODORO_REST = 5
        const val POMODORO_CYCLES = 4
        const val MAX_CYCLES = 8
        /** Above this, a block that costs a parachute to leave needs one on board. */
        const val LONG_MINUTES = 180

        fun start(now: Long, minutes: Int) = FocusSession(now, now + minutes.coerceIn(1, MAX_MINUTES) * MINUTE)

        fun pomodoroMinutes(work: Int, rest: Int, cycles: Int) =
            (cycles * work + (cycles - 1) * rest).coerceAtMost(MAX_MINUTES)

        fun pomodoro(
            now: Long,
            work: Int = POMODORO_WORK,
            rest: Int = POMODORO_REST,
            cycles: Int = POMODORO_CYCLES,
        ) = FocusSession(now, now + pomodoroMinutes(work, rest, cycles) * MINUTE, work, rest)
    }
}

/** What the launcher is allowed to show. These are launcher-level restrictions only. */
object Visibility {
    fun visible(apps: List<AppEntry>, locked: Boolean, allowed: List<String>): List<AppEntry> {
        if (!locked) return apps
        val keys = AppKey.resolveAll(allowed, apps).mapTo(HashSet()) { it.key }
        return apps.filter { it.key in keys }
    }
}
