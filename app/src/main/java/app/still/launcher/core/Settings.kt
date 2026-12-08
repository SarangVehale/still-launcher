package app.still.launcher.core

enum class Typeface { OUTFIT, GROTESK, LIGHT, SANS, SERIF, MONO }

/**
 * Warm dark tiles, warm light tiles, or plain black with none. [AUTO] is light by day and
 * dark between two times you set; [SYSTEM] follows the phone's own dark theme.
 */
enum class Theme { GRAPHITE, PAPER, CLASSIC, AUTO, SYSTEM }

object ThemeClock {
    /** Whether [now] falls between [darkFrom] and [lightFrom], all in minutes after midnight. */
    fun isDark(now: Int, darkFrom: Int, lightFrom: Int) = when {
        darkFrom == lightFrom -> false
        darkFrom < lightFrom -> now >= darkFrom && now < lightFrom
        else -> now >= darkFrom || now < lightFrom
    }

    /** The theme that is drawn: [theme] itself, or paper or graphite for the two automatic ones. */
    fun resolve(theme: Theme, now: Int, darkFrom: Int, lightFrom: Int, systemDark: Boolean) = when (theme) {
        Theme.AUTO -> if (isDark(now, darkFrom, lightFrom)) Theme.GRAPHITE else Theme.PAPER
        Theme.SYSTEM -> if (systemDark) Theme.GRAPHITE else Theme.PAPER
        else -> theme
    }
}

enum class Accent { EMBER, RED, LIME, SKY, VIOLET, MONO }

enum class TextSize(val scale: Float) { SMALL(0.85f), NORMAL(1f), LARGE(1.15f), HUGE(1.3f) }

/** How large figures are drawn. */
enum class ClockStyle { BLOCKS, DOTS, TYPE }

/**
 * A configurable gesture target, stored as text: "none", "search", "settings",
 * "focus" or "app:<key>". Only actions that need no special permission are offered.
 */
object GestureAction {
    const val NONE = "none"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val FOCUS = "focus"
    const val ALL_APPS = "all_apps"
    const val NOTIFICATIONS = "notifications"
    const val LOCK = "lock"
    val FIXED = listOf(NONE, SEARCH, ALL_APPS, SETTINGS, FOCUS, NOTIFICATIONS)
    private const val APP_PREFIX = "app:"

    fun app(key: String) = APP_PREFIX + key
    fun appKey(action: String) = if (action.startsWith(APP_PREFIX)) action.removePrefix(APP_PREFIX) else null
    // [LOCK] is no longer offered, but an older backup may name it.
    fun isValid(action: String) = action in FIXED || action == LOCK || appKey(action) != null
}
