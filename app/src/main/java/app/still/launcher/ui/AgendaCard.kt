package app.still.launcher.ui

import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import app.still.launcher.Packs
import app.still.launcher.R
import app.still.launcher.core.Agenda
import app.still.launcher.core.Day
import app.still.launcher.core.Event
import app.still.launcher.str
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** The calendar on home, drawn in Still's own type and colours. */
class AgendaCard(private val screen: HomeScreen) {
    private val activity = screen.activity
    private val style = screen.style
    private val colors = screen.colors

    /** When the list next goes out of date by itself. */
    var expires = Long.MAX_VALUE
        private set

    fun build(): View {
        val source = activity.calendar
        expires = Long.MAX_VALUE
        if (!source.allowed) return invitation()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val events = source.events
        val days = Agenda.arrange(events.orEmpty(), now, zone)
        if (events != null) expires = Agenda.nextChange(events, now, zone)

        val list = style.column()
        val next = days.asSequence().flatMap { it.events }.firstOrNull { !it.allDay }
        val today = LocalDate.now()
        for (day in days) {
            list.addView(heading(day, today), LinearLayout.LayoutParams(MATCH, WRAP).apply {
                topMargin = activity.dp(if (list.childCount == 0) 0 else 14)
                bottomMargin = activity.dp(2)
            })
            for (event in day.events) list.addView(row(event, event === next, now), MATCH, WRAP)
        }
        if (events != null && days.isEmpty()) {
            list.addView(screen.text(str(R.string.nothing_in_the_next_7_days), Type.BODY, colors.muted).apply {
                setPadding(0, activity.dp(24), 0, 0)
            }, MATCH, WRAP)
        }
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(list, MATCH, WRAP)
        }
        // A swipe scrolls the list while it can, and is a gesture when it cannot.
        screen.view.scrollable = scroll

        val add = screen.text("+", Type.TITLE).apply {
            isFocusable = true
            contentDescription = str(R.string.new_event)
            setOnClickListener { activity.newEvent() }
        }
        return FrameLayout(activity).apply {
            background = style.card(colors.surface)
            clipToOutline = true
            setPadding(style.inner, activity.dp(16), style.inner, activity.dp(8))
            addView(scroll, MATCH, MATCH)
            addView(add, FrameLayout.LayoutParams(activity.dp(40), activity.dp(36), Gravity.TOP or Gravity.END).apply {
                topMargin = -activity.dp(10)
                marginEnd = -activity.dp(10)
            })
        }
    }

    private fun invitation() = screen.tile(colors.surface) { activity.allowCalendar() }.apply {
        addView(screen.text(str(R.string.show_your_calendar), Type.BODY, strong = true))
        addView(screen.text(str(R.string.every_account_synced_to_this_phone), Type.LABEL, colors.muted).apply {
            setPadding(style.inner, activity.dp(6), style.inner, 0)
        })
    }

    private fun heading(day: Day, today: LocalDate) = style.label(
        when (day.date) {
            today -> str(R.string.today)
            today.plusDays(1) -> str(R.string.tomorrow)
            else -> day.date.format(DateTimeFormatter.ofPattern("EEE d MMM", Packs.locale))
        },
        if (day.date == today) colors.text else colors.muted,
    )

    private fun row(event: Event, next: Boolean, now: Long) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = style.pressable(colors.surface, activity.dp(12).toFloat())
        isFocusable = true
        setPadding(0, activity.dp(7), 0, activity.dp(7))
        setOnClickListener { activity.openEvent(event) }

        // The next thing with a time is the one picked out.
        addView(View(activity).apply {
            background = style.shape(if (next) colors.accent else colors.muted, activity.dp(2).toFloat())
        }, activity.dp(4), activity.dp(34))

        val words = style.column()
        words.addView(style.text(event.title, Type.BODY).apply {
            typeface = style.strong
            maxLines = if (event.allDay) 2 else 1
            ellipsize = TextUtils.TruncateAt.END
        })
        words.addView(style.text(times(event, now), Type.LABEL, if (next) colors.text else colors.muted))
        addView(words, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = activity.dp(12) })

        val link = event.link
        if (link != null) {
            addView(join(link, event, next), LinearLayout.LayoutParams(activity.dp(72), activity.dp(48)).apply {
                marginStart = activity.dp(6)
            })
        }
    }

    /**
     * Every meeting's button is the same size; the next one's is filled with the accent. The
     * button is 64 by 34 dp, inside a 72 by 48 dp touch target.
     */
    private fun join(link: String, event: Event, next: Boolean): View {
        val pill = screen.text(str(R.string.join), Type.LABEL, if (next) colors.onAccent else colors.text, strong = true).apply {
            background = style.pressable(if (next) colors.accent else colors.background, activity.dp(17).toFloat())
            isDuplicateParentStateEnabled = true
        }
        return FrameLayout(activity).apply {
            isFocusable = true
            contentDescription = str(R.string.join_event, event.title)
            setOnClickListener { activity.openLink(link) }
            addView(pill, FrameLayout.LayoutParams(activity.dp(64), activity.dp(34), Gravity.CENTER))
        }
    }

    private fun times(event: Event, now: Long): String {
        if (event.allDay) return str(R.string.all_day)
        val format = DateFormat.getTimeFormat(activity)
        val range = "${format.format(Date(event.begin))} – ${format.format(Date(event.end))}"
        return if (event.begin <= now) str(R.string.now_range, range) else range
    }
}
