package app.still.launcher.block

import app.still.launcher.StillApp
import app.still.launcher.core.ExitRule
import app.still.launcher.core.FocusSession
import app.still.launcher.data.Prefs

/**
 * The one thing the Quick Settings tile and the launcher shortcut do: start a block, or pause
 * it, or pick it up again. Ending one is left to the app, where it costs a parachute.
 */
object Press {
    enum class Outcome { STARTED, PAUSED, RESUMED, NEEDS_PARACHUTE }

    /** What a press would do now. */
    fun next(prefs: Prefs, now: Long = System.currentTimeMillis()): Outcome {
        val session = prefs.session(now) ?: return Outcome.STARTED
        return if (session.paused) Outcome.RESUMED else Outcome.PAUSED
    }

    fun press(app: StillApp, now: Long = System.currentTimeMillis()): Outcome {
        val prefs = app.prefs
        return when (next(prefs, now)) {
            Outcome.STARTED -> if (start(prefs, now)) Outcome.STARTED else Outcome.NEEDS_PARACHUTE
            Outcome.PAUSED -> Outcome.PAUSED.also { prefs.pause(now) }
            else -> Outcome.RESUMED.also { prefs.resume(now) }
        }
    }

    /** Starts the Pomodoro as set in Settings. False when it would need a parachute that is not there. */
    fun start(prefs: Prefs, now: Long = System.currentTimeMillis()): Boolean {
        val session = FocusSession.pomodoro(
            now, prefs.pomodoroWork, prefs.pomodoroRest, prefs.pomodoroRounds, prefs.pomodoroLong,
        )
        if (prefs.exitRule == ExitRule.PARACHUTE && prefs.parachutes().count == 0 &&
            session.remaining(now) > FocusSession.LONG_MINUTES * FocusSession.MINUTE
        ) {
            return false
        }
        prefs.begin(session)
        return true
    }
}
