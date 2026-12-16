package app.still.launcher.core

/**
 * A focus session is a few numbers. Nothing runs while the launcher is hidden: its state is
 * worked out from the clock the next time it is read.
 *
 * With [work] and [rest] above zero the session alternates between them (Pomodoro) and the
 * launcher is open during the rests.
 *
 * While paused ([pausedAt] above zero) the clock stands still; resuming moves both ends of the
 * session on by the length of the pause. Focus before [countedFrom] is already on record.
 */
data class FocusSession(
    val startAt: Long,
    val endAt: Long,
    val work: Int = 0,
    val rest: Int = 0,
    val pausedAt: Long = 0,
    val countedFrom: Long = startAt,
    val openWhenPaused: Boolean = false,
) {
    val pomodoro get() = work > 0 && rest > 0
    val paused get() = pausedAt > 0

    /** The moment the session has got to: it stays put during a pause. */
    private fun at(now: Long) = if (paused) pausedAt else now

    fun isExpired(now: Long) = at(now) >= endAt
    fun remaining(now: Long) = (endAt - at(now)).coerceAtLeast(0L)

    private fun phase(now: Long) = (at(now) - startAt).coerceAtLeast(0L) % ((work + rest) * MINUTE)

    fun isBreak(now: Long) = pomodoro && !isExpired(now) && phase(now) >= work * MINUTE

    /** The whole phone may be used: a Pomodoro break, or a pause set to open it. */
    fun isOpen(now: Long) = isBreak(now) || (paused && openWhenPaused)

    fun pause(now: Long) = if (paused) this else copy(pausedAt = now, countedFrom = now)

    fun resume(now: Long) = if (!paused) {
        this
    } else {
        moved(now - pausedAt).copy(pausedAt = 0, countedFrom = now)
    }

    /** Ends the focus time or break on show and starts what comes after it. Only a Pomodoro has one. */
    fun skip(now: Long): FocusSession {
        if (!pomodoro || isExpired(now)) return this
        val skipped = moved(-periodRemaining(now))
        return if (paused) skipped else skipped.copy(countedFrom = now)
    }

    /**
     * The moment a break ran out and the next focus time should have started, if nobody has
     * resumed or skipped since. Used when focus times wait for play.
     */
    fun focusDue(now: Long): Long? {
        if (!pomodoro || paused) return null
        val cycle = (work + rest) * MINUTE
        val next = startAt + ((countedFrom - startAt).coerceAtLeast(0) / cycle + 1) * cycle
        return next.takeIf { it <= now && it < endAt }
    }

    /** Puts the current round, break or block back to its full length. */
    fun restartPeriod(now: Long): FocusSession {
        val length = when {
            !pomodoro -> endAt - startAt
            isBreak(now) -> rest * MINUTE
            else -> work * MINUTE
        }
        val done = if (pomodoro) length - periodRemaining(now) else length - remaining(now)
        val again = moved(done.coerceAtLeast(0))
        return if (paused) again else again.copy(countedFrom = now)
    }

    private fun moved(by: Long) = copy(startAt = startAt + by, endAt = endAt + by)

    /** How many rounds of work a Pomodoro has, and which one it is on, counting from 1. */
    val rounds get() = if (pomodoro) ((endAt - startAt) / MINUTE + rest).toInt() / (work + rest) else 0
    fun round(now: Long) = if (pomodoro) {
        (((at(now) - startAt).coerceAtLeast(0) / ((work + rest) * MINUTE)).toInt() + 1).coerceAtMost(rounds)
    } else {
        0
    }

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
        val end = at(until).coerceIn(startAt, endAt)
        val spans = if (!pomodoro) {
            listOf(startAt until end)
        } else {
            val cycle = (work + rest) * MINUTE
            (startAt until end step cycle).map { it until minOf(it + work * MINUTE, end) }
        }
        return spans.map { maxOf(it.first, countedFrom) until it.last + 1 }.filterNot { it.isEmpty() }
    }

    fun extended(minutes: Int) = copy(endAt = endAt + minutes * MINUTE)

    companion object {
        const val MINUTE = 60_000L
        const val MAX_MINUTES = 12 * 60
        const val POMODORO_WORK = 25
        const val POMODORO_REST = 5
        const val POMODORO_CYCLES = 4
        const val MAX_CYCLES = 15
        /** Above this, a block that costs a parachute to leave needs one on board. */
        const val LONG_MINUTES = 180
        /** A pause left this long ends the block. */
        const val MAX_PAUSE = MAX_MINUTES * MINUTE

        fun start(now: Long, minutes: Int) = FocusSession(now, now + minutes.coerceIn(1, MAX_MINUTES) * MINUTE)

        /** The most rounds that fit whole within the longest block, so that none is cut short. */
        fun maxCycles(work: Int, rest: Int) = ((MAX_MINUTES + rest) / (work + rest)).coerceIn(1, MAX_CYCLES)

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
