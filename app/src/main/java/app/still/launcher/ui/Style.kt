package app.still.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface as AndroidTypeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import app.still.launcher.core.Accent
import app.still.launcher.core.Theme
import app.still.launcher.core.Typeface
import app.still.launcher.data.Prefs
import app.still.launcher.tracking

/**
 * Colours by role. Every screen draws only from these.
 * [surface] is a tile, [raised] a pressed or inset part of one.
 */
class Colors(
    val background: Int,
    val surface: Int,
    val raised: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val onAccent: Int,
    val light: Boolean,
) {
    companion object {
        fun of(theme: Theme, accent: Accent): Colors {
            val light = theme == Theme.PAPER
            val text = when (theme) {
                Theme.PAPER -> 0xFF4E4948.toInt()
                Theme.CLASSIC -> 0xFFFFFFFF.toInt()
                else -> 0xFFF3F1EC.toInt()
            }
            // Paper needs deeper accents to stay readable.
            val chosen = when (accent) {
                Accent.EMBER -> if (light) 0xFFF55314 else 0xFFFF6B2C
                Accent.RED -> if (light) 0xFFD22B20 else 0xFFFF3030
                Accent.LIME -> if (light) 0xFF4C7300 else 0xFFC6F24A
                Accent.SKY -> if (light) 0xFF0A66B8 else 0xFF5CB8FF
                Accent.VIOLET -> if (light) 0xFF5E3FD0 else 0xFFA98CFF
                Accent.MONO -> text.toLong()
            }.toInt()
            return when (theme) {
                Theme.PAPER -> Colors(
                    0xFFE0E0E0.toInt(), 0xFFFFFFFF.toInt(), 0xFFD3D2D2.toInt(),
                    text, 0xFF6E6867.toInt(), chosen, 0xFFFFFFFF.toInt(), true,
                )
                // Black, white, grey and the accent. Tiles are black, told apart by a faint
                // second tone only.
                Theme.CLASSIC -> Colors(
                    0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF1A1A1A.toInt(),
                    text, 0xFF808080.toInt(), chosen, 0xFF000000.toInt(), false,
                )
                // Graphite. The automatic themes are resolved before they get here.
                else -> Colors(
                    0xFF000000.toInt(), 0xFF1C1B19.toInt(), 0xFF2E2C29.toInt(),
                    text, 0xFF918D85.toInt(), chosen, 0xFF000000.toInt(), false,
                )
            }
        }
    }
}

val Context.systemDark: Boolean
    get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Text sizes in sp, before the user's size setting. */
object Type {
    const val CLOCK = 88f
    const val NUMERAL = 40f
    const val TITLE = 32f
    const val APP = 23f
    const val BODY = 17f
    const val LABEL = 12f
}

/** The least height, in dp, of a control that is touched: Android's own guidance. */
const val TOUCH = 48

private const val CAPPED_SCALE = 1.3f

class Style(val context: Context, private val prefs: Prefs) {
    val colors = Colors.of(prefs.look(context.systemDark), prefs.accent)

    /** Text starts here: [edge] to a tile, then [inner] inside it. */
    val margin get() = context.dp(32)
    val edge get() = context.dp(12)
    val inner get() = context.dp(18)
    val radius get() = context.dp(24).toFloat()

    /** For the timer: Outfit at its thinnest, so that it looks the same whatever the phone's font. */
    val thin: AndroidTypeface by lazy {
        AndroidTypeface.Builder(context.assets, "fonts/outfit.ttf").setFontVariationSettings("'wght' 100").build()
    }

    val typeface: AndroidTypeface = font(prefs.typeface, strong = false)
    val strong: AndroidTypeface = font(prefs.typeface, strong = true)

    private fun font(choice: Typeface, strong: Boolean): AndroidTypeface = cache.getOrPut("$choice$strong") {
        fun bundled(file: String, weight: Int) = AndroidTypeface.Builder(context.assets, "fonts/$file")
            .setFontVariationSettings("'wght' $weight")
            .build()

        fun system(family: String, style: Int = AndroidTypeface.NORMAL) = AndroidTypeface.create(family, style)
        when (choice) {
            Typeface.OUTFIT -> bundled("outfit.ttf", if (strong) 600 else 400)
            Typeface.GROTESK -> bundled("space_grotesk.ttf", if (strong) 600 else 400)
            Typeface.LIGHT -> system(if (strong) "sans-serif" else "sans-serif-light")
            Typeface.SANS -> system(if (strong) "sans-serif-medium" else "sans-serif")
            Typeface.SERIF -> system("serif", if (strong) AndroidTypeface.BOLD else AndroidTypeface.NORMAL)
            Typeface.MONO -> system("monospace", if (strong) AndroidTypeface.BOLD else AndroidTypeface.NORMAL)
        }
    }

    fun apply(view: TextView, size: Float, color: Int) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size * prefs.textSize.scale)
        view.typeface = typeface
        view.setTextColor(color)
        view.includeFontPadding = false
    }

    /** Whether the phone's text is set so large that bars of a fixed height would cut it off. */
    val largeText get() = context.resources.configuration.fontScale > CAPPED_SCALE

    /**
     * For a name in a bar of fixed height: it grows with the phone's text size, but only as far
     * as still shows the whole word. Text that has room to wrap or scroll is never capped.
     */
    fun capped(view: TextView, size: Float) {
        val scale = minOf(context.resources.configuration.fontScale, CAPPED_SCALE)
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size * prefs.textSize.scale * scale)
    }

    fun text(value: CharSequence, size: Float = Type.BODY, color: Int = colors.text) =
        TextView(context).apply {
            apply(this, size, color)
            text = value
        }

    /** Small spaced capitals used for captions, section names and screen titles. */
    fun label(value: String, color: Int = colors.muted) = text(value.uppercase(), Type.LABEL, color).apply {
        typeface = strong
        letterSpacing = tracking(0.16f)
        if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

    fun shape(color: Int, corner: Float = radius) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = corner
    }

    /** A shape that changes tone while pressed or focused. */
    fun pressable(color: Int, corner: Float = radius): Drawable = StateListDrawable().apply {
        // On a flat Classic background a press shows in the text colour only.
        val pressed = if (colors.raised == colors.background) color else colors.raised
        if (color == colors.accent) {
            addState(intArrayOf(android.R.attr.state_pressed), shape(colors.muted, corner))
        } else {
            addState(intArrayOf(android.R.attr.state_pressed), shape(pressed, corner))
            addState(intArrayOf(android.R.attr.state_focused), shape(pressed, corner))
        }
        addState(intArrayOf(), shape(color, corner))
    }

    /** A tile's background. Classic's black tiles are outlined so that they can be seen. */
    fun card(color: Int, corner: Float = radius) = shape(color, corner).apply {
        if (color == this@Style.colors.background) setStroke(context.dp(1), this@Style.colors.raised)
    }

    /** Puts a view on a tile, with the standard inner space. */
    fun tile(view: View, vertical: Int = 18) {
        view.background = card(colors.surface)
        view.setPadding(inner, context.dp(vertical), inner, context.dp(vertical))
    }

    /** Press turns text muted; keyboard or d-pad focus turns it the accent colour. */
    fun pressColors(normal: Int) = ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_pressed),
            intArrayOf(android.R.attr.state_focused),
            intArrayOf(),
        ),
        intArrayOf(if (normal == colors.muted) colors.text else colors.muted, colors.accent, normal),
    )

    /** A tappable line of text with a comfortable touch target. */
    fun button(value: CharSequence, size: Float = Type.BODY, color: Int = colors.text, onClick: () -> Unit) =
        text(value, size).apply {
            setTextColor(pressColors(color))
            gravity = Gravity.CENTER_VERTICAL
            minHeight = context.dp(48)
            isFocusable = true
            isHapticFeedbackEnabled = true
            setOnClickListener {
                Haptics.tap(it)
                onClick()
            }
        }

    /** A quiet action in small spaced capitals. */
    fun action(value: String, color: Int = colors.muted, onClick: () -> Unit) =
        button(value.uppercase(), Type.LABEL, color, onClick).apply {
            typeface = strong
            letterSpacing = tracking(0.16f)
            contentDescription = value
        }

    /** A rounded button. [filled] uses the accent colour. */
    fun pill(value: CharSequence, filled: Boolean = false, onClick: () -> Unit) =
        text(value, Type.BODY).apply {
            typeface = strong
            setTextColor(if (filled) colors.onAccent else colors.text)
            // Classic has no tiles, so its accent button is accent text.
            if (colors.surface == colors.background) {
                setTextColor(pressColors(if (filled) colors.accent else colors.text))
            } else {
                background = pressable(if (filled) colors.accent else colors.surface, context.dp(32).toFloat())
            }
            gravity = Gravity.CENTER
            minHeight = context.dp(56)
            setPadding(context.dp(24), 0, context.dp(24), 0)
            isFocusable = true
            setOnClickListener {
                Haptics.tap(it)
                onClick()
            }
        }

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    fun gap(height: Int) = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH, context.dp(height))
    }

    /** "● text" with an accent point: the one mark that means "this matters". */
    fun withPoint(value: String): CharSequence = SpannableString("●  $value").apply {
        setSpan(ForegroundColorSpan(colors.accent), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private companion object {
        val cache = HashMap<String, AndroidTypeface>()
    }
}
