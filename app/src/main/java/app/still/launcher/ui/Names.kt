package app.still.launcher.ui

import app.still.launcher.R
import app.still.launcher.core.Accent
import app.still.launcher.core.ChimeTone
import app.still.launcher.core.ClockStyle
import app.still.launcher.core.Period
import app.still.launcher.core.Sound
import app.still.launcher.core.TextSize
import app.still.launcher.core.Theme
import app.still.launcher.core.Typeface
import app.still.launcher.str

/**
 * What each choice is called on screen. The enums live in `core`, which knows nothing of
 * Android, so their words are set here.
 */
fun label(value: Enum<*>): String {
    val id = when (value) {
        Sound.OFF -> R.string.off
        Sound.RAIN -> R.string.n_rain
        Sound.WAVES -> R.string.n_waves
        Sound.WHITE -> R.string.n_white
        Sound.CITY -> R.string.n_city
        Sound.BROWN -> R.string.n_brown
        Sound.BREEZE -> R.string.n_breeze
        Sound.BROOK -> R.string.n_brook
        Sound.CAMPFIRE -> R.string.n_campfire
        Sound.HEATER -> R.string.n_heater
        Sound.TICKING -> R.string.n_ticking
        Sound.STREAM -> R.string.n_stream
        ChimeTone.NOTES -> R.string.n_notes
        ChimeTone.BELL -> R.string.n_bell
        ChimeTone.WOOD -> R.string.n_wood
        ChimeTone.RISE -> R.string.n_rise
        Theme.GRAPHITE -> R.string.n_graphite
        Theme.PAPER -> R.string.n_paper
        Theme.CLASSIC -> R.string.n_classic
        Theme.AUTO -> R.string.n_auto
        Theme.SYSTEM -> R.string.n_system
        Accent.EMBER -> R.string.n_ember
        Accent.RED -> R.string.n_red
        Accent.LIME -> R.string.n_lime
        Accent.SKY -> R.string.n_sky
        Accent.VIOLET -> R.string.n_violet
        Accent.MONO -> R.string.n_mono
        TextSize.SMALL -> R.string.n_small
        TextSize.NORMAL -> R.string.n_normal
        TextSize.LARGE -> R.string.n_large
        TextSize.HUGE -> R.string.n_huge
        Typeface.OUTFIT -> R.string.n_outfit
        Typeface.GROTESK -> R.string.n_grotesk
        Typeface.LIGHT -> R.string.n_light
        Typeface.SANS -> R.string.n_sans
        Typeface.SERIF -> R.string.n_serif
        Typeface.MONO -> R.string.n_mono
        ClockStyle.BLOCKS -> R.string.n_blocks
        ClockStyle.DOTS -> R.string.n_dots
        ClockStyle.TYPE -> R.string.typeface
        Period.Span.DAY -> R.string.day
        Period.Span.WEEK -> R.string.week
        Period.Span.MONTH -> R.string.month
        Period.Span.YEAR -> R.string.year
        else -> return value.name.lowercase().replaceFirstChar { it.uppercase() }
    }
    return str(id)
}

/** What a list of allowed apps is called on screen. */
fun listTitle(prefs: app.still.launcher.data.Prefs, slot: Int): String =
    if (slot == 0) str(R.string.default_list) else prefs.listName(slot)
