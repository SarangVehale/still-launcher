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
    /** The longer break after every [LONG_EVERY]th round; 0 for none. */
    val longRest: Int = 0,
) {
    val pomodoro get() = work > 0 && rest > 0
    val paused get() = pausedAt > 0

    /** The moment the session has got to: it stays put during a pause. */
    private fun at(now: Long) = if (paused) pausedAt else now

    fun isExpired(now: Long) = at(now) >= endAt
    fun remaining(now: Long) = (endAt - at(now)).coerceAtLeast(0L)

    // --- The timetable: rounds are numbered from 0, and only a Pomodoro has them. ---

    /** When round [index] starts, counted from the start of the session. */
    private fun startOf(index: Int) = startOf(index, work, rest, longRest) * MINUTE

    /** The round, or the break after it, that [elapsed] falls in. */
    private fun indexAt(elapsed: Long): Int {
        var index = 0
        while (startOf(index + 1) <= elapsed) index++
        return index
    }

    private fun breakAfter(index: Int) = (startOf(index + 1) - startOf(index)) - work * MINUTE

    private fun elapsed(now: Long) = (at(now) - startAt).coerceAtLeast(0L)

    /** Time since the current round started. */
    private fun phase(now: Long) = elapsed(now).let { it - startOf(indexAt(it)) }

    fun isBreak(now: Long) = pomodoro && !isExpired(now) && phase(now) >= work * MINUTE

    /** Whether the break on show, or the next one, is the long one. */
    fun isLong(now: Long) = longRest > 0 && pomodoro && (indexAt(elapsed(now)) + 1) % LONG_EVERY == 0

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

    /** Whether something follows the period on show, so that there is something to skip to. */
    fun canSkip(now: Long) = pomodoro && !isExpired(now) && (isBreak(now) || periodRemaining(now) < remaining(now))

    /**
     * The first break or focus time that should have started since [countedFrom], if it has by
     * [now]. Used when each one waits for play: the session is paused at that moment.
     */
    fun periodDue(now: Long): Long? {
        if (!pomodoro || paused) return null
        val counted = (countedFrom - startAt).coerceAtLeast(0)
        val index = indexAt(counted)
        val rest = startOf(index) + work * MINUTE
        val next = startAt + if (counted < rest) rest else startOf(index + 1)
        return next.takeIf { it <= now && it < endAt }
    }

    /** Paused with the whole period still to run: a round or break that has not been started. */
    fun waiting(now: Long) = pomodoro && paused && periodRemaining(now) == periodLength(now)

    /** The full length of the round or break on show; the whole block without Pomodoro. */
    private fun periodLength(now: Long) = when {
        !pomodoro -> endAt - startAt
        isBreak(now) -> breakAfter(indexAt(elapsed(now)))
        else -> work * MINUTE
    }

    /** Puts the current round, break or block back to its full length. */
    fun restartPeriod(now: Long): FocusSession {
        val done = periodLength(now) - if (pomodoro) periodRemaining(now) else remaining(now)
        val again = moved(done.coerceAtLeast(0))
        return if (paused) again else again.copy(countedFrom = now)
    }

    private fun moved(by: Long) = copy(startAt = startAt + by, endAt = endAt + by)

    /** How many rounds of work a Pomodoro has, and which one it is on, counting from 1. */
    val rounds get() = if (pomodoro) indexAt((endAt - startAt - 1).coerceAtLeast(0)) + 1 else 0
    fun round(now: Long) = if (pomodoro) (indexAt(elapsed(now)) + 1).coerceAtMost(rounds) else 0

    /** Time left in the current work or rest period; the whole remainder without Pomodoro. */
    fun periodRemaining(now: Long): Long {
        if (!pomodoro) return remaining(now)
        val p = phase(now)
        val left = if (p < work * MINUTE) work * MINUTE - p else work * MINUTE + breakAfter(indexAt(elapsed(now))) - p
        return left.coerceAtMost(remaining(now))
    }

    /** How much of the current work or rest period has passed, from 0 to 1. */
    fun progress(now: Long): Float {
        val length = periodLength(now)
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
            generateSequence(0) { it + 1 }.map { startAt + startOf(it) }.takeWhile { it < end }
                .map { it until minOf(it + work * MINUTE, end) }.toList()
        }
        return spans.map { maxOf(it.first, countedFrom) until it.last + 1 }.filterNot { it.isEmpty() }
    }

    fun extended(minutes: Int) = copy(endAt = endAt + minutes * MINUTE)

    companion object {
        const val MINUTE = 60_000L
        const val MAX_MINUTES = 12 * 60
        const val POMODORO_WORK = 25
        const val POMODORO_REST = 5
        const val POMODORO_LONG_REST = 15
        const val POMODORO_CYCLES = 4
        const val LONG_EVERY = 4
        const val MAX_CYCLES = 15
        /** Above this, a block that costs a parachute to leave needs one on board. */
        const val LONG_MINUTES = 180
        /** A pause left this long ends the block. */
        const val MAX_PAUSE = MAX_MINUTES * MINUTE

        fun start(now: Long, minutes: Int) = FocusSession(now, now + minutes.coerceIn(1, MAX_MINUTES) * MINUTE)

        /** Minutes from the start of a session to the start of round [index], counted from 0. */
        private fun startOf(index: Int, work: Int, rest: Int, longRest: Int): Long {
            val longs = if (longRest > 0) index / LONG_EVERY else 0
            return index.toLong() * work + (index - longs).toLong() * rest + longs.toLong() * longRest
        }

        /** The most rounds that fit whole within the longest block, so that none is cut short. */
        fun maxCycles(work: Int, rest: Int, longRest: Int = 0) =
            (MAX_CYCLES downTo 2).firstOrNull { length(work, rest, it, longRest) <= MAX_MINUTES } ?: 1

        /** Rounds and the breaks between them, and the long break if the last round earns one. */
        private fun length(work: Int, rest: Int, cycles: Int, longRest: Int): Long {
            val trailing = if (longRest > 0 && cycles % LONG_EVERY == 0) longRest else 0
            return startOf(cycles - 1, work, rest, longRest) + work + trailing
        }

        fun pomodoroMinutes(work: Int, rest: Int, cycles: Int, longRest: Int = 0) =
            length(work, rest, cycles, longRest).coerceAtMost(MAX_MINUTES.toLong()).toInt()

        fun pomodoro(
            now: Long,
            work: Int = POMODORO_WORK,
            rest: Int = POMODORO_REST,
            cycles: Int = POMODORO_CYCLES,
            longRest: Int = 0,
        ) = FocusSession(
            now, now + pomodoroMinutes(work, rest, cycles, longRest) * MINUTE, work, rest, longRest = longRest,
        )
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
