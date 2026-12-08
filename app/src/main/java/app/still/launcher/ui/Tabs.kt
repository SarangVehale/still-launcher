package app.still.launcher.ui

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import app.still.launcher.core.AppEntry
import app.still.launcher.core.Tally
import app.still.launcher.core.AppKey
import app.still.launcher.core.History
import app.still.launcher.data.Prefs
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val GAP = HomeScreen.GAP

/** The apps that stay usable during a block, with the ones that are always there. */
class AllowedTab(private val screen: HomeScreen) {
    private val activity = screen.activity
    private val colors = screen.colors
    private val style = screen.style
    private val prefs get() = screen.prefs

    fun build(content: LinearLayout, editable: Boolean) {
        val (left, right) = screen.columns(content, 1.5f, 1f)
        val chosen = AppKey.resolveAll(prefs.allowed, activity.apps.apps)
        val across = if (screen.wide) 5 else 4

        val grid = screen.column()
        val cells = chosen.size + if (editable && chosen.size < Prefs.ALLOWED) 1 else 0
        for (line in 0 until (cells + across - 1) / across) {
            val row = screen.row()
            for (column in 0 until across) {
                val index = line * across + column
                row.addView(cell(chosen.getOrNull(index), index < cells, editable), screen.across(1f, row))
            }
            grid.addView(row, screen.fixed(if (screen.compact) 76 else 96, top = if (line == 0) 0 else GAP))
        }
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            addView(grid, MATCH, WRAP)
        }
        screen.view.scrollable = scroll

        left.addView(screen.caption(if (editable) "Open during a block" else "Locked until the block ends"),
            screen.fixed(26, top = 0))
        left.addView(scroll, screen.share(1f))

        val always = screen.row().apply {
            gravity = Gravity.CENTER_VERTICAL
            background = style.card(colors.surface)
            setPadding(activity.dp(20), 0, activity.dp(12), 0)
        }
        always.addView(
            screen.caption("Always").apply { gravity = Gravity.START },
            LinearLayout.LayoutParams(0, WRAP, 1f),
        )
        for (app in activity.apps.always) {
            val side = activity.dp(if (screen.compact) 42 else 52)
            always.addView(screen.appIcon(app, activity.dp(if (screen.compact) 28 else 34)), side, side)
        }
        right.addView(always, screen.fixed(if (screen.compact) 56 else 72, top = screen.gap(right)))

        val names = activity.apps.music.joinToString(", ") { it.label }.ifEmpty { "None found" }
        val music = screen.row().apply {
            gravity = Gravity.CENTER_VERTICAL
            background = style.card(colors.surface)
            setPadding(activity.dp(20), activity.dp(12), activity.dp(20), activity.dp(12))
            addView(screen.column().apply {
                addView(style.text("Music stays open", Type.BODY).apply { typeface = style.strong })
                addView(style.text(names, Type.LABEL, colors.muted).apply {
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, activity.dp(4), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = activity.dp(12) })
            addView(Switch(activity, colors, prefs.music))
            contentDescription = "Music apps stay open, ${if (prefs.music) "on" else "off"}"
            if (editable) {
                isFocusable = true
                setOnClickListener {
                    prefs.music = !prefs.music
                    activity.allowedChanged()
                }
            }
        }
        right.addView(music, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP) })
        if (screen.wide) right.addView(View(activity), screen.share(1f, top = 0))
    }

    /** One app, the "+" that follows the last, or an empty space that keeps the row's shape. */
    private fun cell(app: AppEntry?, used: Boolean, editable: Boolean): View {
        if (app == null && !used) return View(activity)
        val slot = screen.tile(colors.surface) {
            when {
                app != null -> activity.launch(app)
                editable -> activity.addAllowed()
            }
        }
        if (app == null) {
            slot.addView(screen.text("+", Type.TITLE, colors.muted))
            slot.contentDescription = "Add an app"
            return slot
        }
        val side = activity.dp(if (screen.compact) 28 else 38)
        val icon = ImageView(activity).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        activity.bindIcon(icon, app, side)
        slot.addView(icon, side, side)
        slot.addView(screen.text(app.label, Type.LABEL).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(activity.dp(6), activity.dp(if (screen.compact) 2 else 8), activity.dp(6), 0)
        }, MATCH, WRAP)
        slot.contentDescription = app.label
        slot.setOnLongClickListener {
            activity.showAppMenu(app)
            true
        }
        return slot
    }
}

/** Three blocks that start by themselves: days of the week and a start and end time. */
class RoutinesTab(private val screen: HomeScreen) {
    private val activity = screen.activity
    private val colors = screen.colors
    private val style = screen.style
    private val prefs get() = screen.prefs

    private var selected = 0

    fun build(content: LinearLayout) {
        val (left, right) = screen.columns(content)
        val routine = prefs.routine(selected)
        val ink = if (routine.enabled) colors.text else colors.muted

        val hero = screen.tile(colors.surface)
        val times = screen.row()
        val start = screen.figures(ink, tall = 56).apply { text = screen.time(routine.start) }
        val end = screen.figures(ink, tall = 56).apply { text = screen.time(routine.end) }
        times.addView(start, LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = activity.dp(18) })
        times.addView(end, LinearLayout.LayoutParams(0, MATCH, 1f).apply {
            marginStart = activity.dp(28)
            marginEnd = activity.dp(18)
        })
        hero.addView(times, screen.share(1f, top = 0))
        val day = screen.figures()
        hero.addView(day, screen.fixed(24, top = 0).apply {
            marginStart = activity.dp(18)
            marginEnd = activity.dp(18)
            bottomMargin = activity.dp(18)
        })
        fun drawDay(from: Int, to: Int) {
            // Half hours across the day; an overnight routine is shown up to midnight.
            val last = if (to > from) (to - 1) / 30 else 47
            day.line(48, from / 30..last, if (routine.enabled) colors.accent else colors.muted)
        }
        drawDay(routine.start, routine.end)
        left.addView(hero, screen.share(if (screen.wide) 0.65f else 0.28f, top = 0))

        val pick = screen.row()
        for (i in 0 until Prefs.ROUTINES) {
            val other = prefs.routine(i)
            val ink = if (i == selected) colors.surface else colors.text
            val tile = screen.tile(if (i == selected) colors.text else colors.surface) {
                selected = i
                screen.render()
            }
            tile.addView(screen.caption("No. ${i + 1}", if (other.enabled) colors.accent else if (i == selected) colors.surface else colors.muted))
            tile.addView(screen.text(screen.time(other.start), Type.BODY, ink, strong = true).apply {
                setPadding(0, activity.dp(6), 0, 0)
            })
            tile.isSelected = i == selected
            pick.addView(tile, screen.across(1f, pick))
        }
        val toggle = screen.tile(colors.surface) {
            prefs.setRoutine(selected, routine.copy(enabled = !routine.enabled))
            activity.routinesChanged()
        }
        toggle.addView(Switch(activity, colors, routine.enabled))
        toggle.contentDescription = "Routine ${selected + 1} " + if (routine.enabled) "on" else "off"
        pick.addView(toggle, screen.across(1f, pick))
        left.addView(pick, screen.share(if (screen.wide) 0.35f else 0.14f))

        val week = screen.row().apply {
            background = style.card(colors.surface)
            setPadding(activity.dp(10), activity.dp(12), activity.dp(10), activity.dp(12))
        }
        val names = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        for ((index, name) in names.withIndex()) {
            val on = routine.onDay(index)
            val column = screen.column().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                isFocusable = true
                isSelected = on
                contentDescription = "$name ${if (on) "on" else "off"}"
                setOnClickListener {
                    prefs.setRoutine(selected, routine.toggled(index))
                    activity.routinesChanged()
                }
            }
            column.addView(screen.text(name.take(1), Type.BODY, colors.muted, strong = true))
            column.addView(View(activity).apply {
                background = style.shape(if (on) colors.accent else colors.background, activity.dp(10).toFloat())
            }, screen.share(1f, top = 10))
            week.addView(column, LinearLayout.LayoutParams(0, MATCH, 1f).apply {
                marginStart = activity.dp(3)
                marginEnd = activity.dp(3)
            })
        }
        right.addView(week, screen.share(if (screen.wide) 0.6f else 0.32f, top = screen.gap(right)))

        val wheels = screen.row()
        fun wheel(title: String, value: Int, figures: Figures, save: (Int) -> Unit) {
            var current = value
            val column = screen.column().apply { background = style.card(colors.surface) }
            // Turning redraws the figures only; the rest is rebuilt when the finger lifts.
            val wheel = Wheel(activity, colors, vertical = false, "$title time") { delta ->
                current = Math.floorMod(current + delta * 15, 24 * 60)
                figures.text = screen.time(current)
                save(current)
                val changed = prefs.routine(selected)
                drawDay(changed.start, changed.end)
            }
            wheel.onRelease = screen::render
            column.addView(wheel, screen.share(1f, top = 8))
            column.addView(screen.caption(title), LinearLayout.LayoutParams(MATCH, WRAP).apply {
                topMargin = activity.dp(4)
                bottomMargin = activity.dp(10)
            })
            wheels.addView(column, screen.across(1f, wheels))
        }
        wheel("Start", routine.start, start) { prefs.setRoutine(selected, prefs.routine(selected).copy(start = it)) }
        wheel("End", routine.end, end) { prefs.setRoutine(selected, prefs.routine(selected).copy(end = it)) }
        right.addView(wheels, screen.share(if (screen.wide) 0.4f else 0.18f))

        right.addView(
            screen.text(
                "A routine starts a block by itself, such as weekdays 9 to 12. " +
                    "Needs a parachute unless ending early is free.",
                Type.LABEL, colors.muted,
            ),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(12) },
        )
    }
}

/** Focused time by hour, day or month, stepped through with a dial. */
class StatsTab(private val screen: HomeScreen) {
    private val activity = screen.activity
    private val colors = screen.colors
    private val style = screen.style

    private enum class Span(val title: String) { DAY("Day"), MONTH("Month"), YEAR("Year") }

    private var span = Span.MONTH
    private var cursor: LocalDateTime? = null

    @SuppressLint("SetTextI18n")
    fun build(content: LinearLayout) {
        val hours = screen.prefs.history()
        val days = History.byDay(hours)
        var at = cursor ?: LocalDateTime.now()
        val (left, right) = screen.columns(content)
        val today = LocalDate.now()
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val week = (0L..6L).sumOf { days[monday.plusDays(it)] ?: 0 }
        left.addView(figuresRow(
            formatMinutes(days[today] ?: 0) to "Today",
            formatMinutes(week) to "This week",
            "${History.streak(days, today)}" to "Day streak",
        ), screen.fixed(if (screen.compact) 56 else 72, top = 0))

        val hero = screen.tile(colors.surface)
        val bars = Bars(activity, colors)
        hero.addView(bars, screen.share(1f, top = 22).apply {
            marginStart = activity.dp(20)
            marginEnd = activity.dp(20)
            bottomMargin = activity.dp(18)
        })
        if (days.isEmpty()) {
            hero.addView(screen.text("Finish a block and it shows here.", Type.BODY, colors.muted),
                LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = activity.dp(16) })
        }
        left.addView(hero, screen.share(if (screen.wide) 1f else 0.5f))

        val line = screen.caption("")
        left.addView(line, screen.fixed(if (screen.wide) 20 else 30))
        val period = screen.text("", Type.BODY, strong = true)

        fun show() {
            cursor = at
            val date = at.toLocalDate()
            val minutes: Int
            val title: String
            when (span) {
                Span.DAY -> {
                    bars.show(IntArray(24) { hours[date.atTime(it, 0)] ?: 0 }, at.hour)
                    minutes = hours[date.atTime(at.hour, 0)] ?: 0
                    title = "${at.hour}:00"
                    period.text = date.format(DateTimeFormatter.ofPattern("EEE d MMM"))
                }
                Span.MONTH -> {
                    val first = date.withDayOfMonth(1)
                    bars.show(IntArray(date.lengthOfMonth()) { days[first.plusDays(it.toLong())] ?: 0 }, date.dayOfMonth - 1)
                    minutes = days[date] ?: 0
                    title = date.format(DateTimeFormatter.ofPattern("EEEE d"))
                    period.text = date.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
                }
                Span.YEAR -> {
                    val sums = IntArray(12)
                    for ((day, value) in days) if (day.year == date.year) sums[day.monthValue - 1] += value
                    bars.show(sums, date.monthValue - 1)
                    minutes = sums[date.monthValue - 1]
                    title = date.format(DateTimeFormatter.ofPattern("MMMM"))
                    period.text = date.year.toString()
                }
            }
            line.text = "$title  ·  ${formatMinutes(minutes)}".uppercase()
            bars.contentDescription = line.text
        }

        fun move(next: LocalDateTime) {
            // There is nothing to see in the future.
            at = minOf(next, LocalDateTime.now())
            show()
        }

        fun byPeriod(delta: Long) = move(
            when (span) {
                Span.DAY -> at.plusDays(delta)
                Span.MONTH -> at.plusMonths(delta)
                Span.YEAR -> at.plusYears(delta)
            },
        )

        val switcher = screen.row().apply {
            background = style.card(colors.surface)
        }
        fun arrow(label: String, delta: Long, description: String) =
            style.button(label, Type.APP) { byPeriod(delta) }.apply {
                gravity = Gravity.CENTER
                contentDescription = description
            }
        switcher.addView(arrow("‹", -1, "Earlier"), activity.dp(64), MATCH)
        switcher.addView(period, LinearLayout.LayoutParams(0, MATCH, 1f))
        switcher.addView(arrow("›", 1, "Later"), activity.dp(64), MATCH)
        left.addView(switcher, screen.fixed(if (screen.compact) 44 else 56))

        val lower = screen.row()
        val spans = screen.column()
        for (item in Span.entries) {
            val selected = item == span
            val tile = screen.tile(if (selected) colors.text else colors.surface) {
                span = item
                screen.render()
            }
            tile.addView(screen.text(item.title, Type.BODY, if (selected) colors.surface else colors.text, true))
            tile.isSelected = selected
            spans.addView(tile, screen.share(1f, top = if (spans.childCount > 0) GAP else 0))
        }
        lower.addView(spans, LinearLayout.LayoutParams(activity.dp(86), MATCH))
        val dial = FrameLayout(activity).apply { background = style.card(colors.surface) }
        dial.addView(
            Knob(activity, colors, "Step through the bars") { delta ->
                move(
                    when (span) {
                        Span.DAY -> at.plusHours(delta.toLong())
                        Span.MONTH -> at.plusDays(delta.toLong())
                        Span.YEAR -> at.plusMonths(delta.toLong())
                    },
                )
            },
            FrameLayout.LayoutParams(MATCH, MATCH).apply {
                val m = activity.dp(14)
                setMargins(m, m, m, m)
            },
        )
        lower.addView(dial, screen.across(1f, lower))
        right.addView(lower, screen.share(if (screen.wide) 1f else 0.5f, top = screen.gap(right)))
        show()
        totals(right, hours, days)
    }

    /** What the bars do not show: averages, the best, and what the lock turned away. */
    private fun totals(column: LinearLayout, hours: Map<LocalDateTime, Int>, days: Map<LocalDate, Int>) {
        val tally = screen.prefs.tally()
        val total = days.values.sum()
        val active = days.values.count { it > 0 }
        val best = hours.entries.groupingBy { it.key.hour }.fold(0) { sum, entry -> sum + entry.value }
            .maxByOrNull { it.value }?.key
        val height = if (screen.compact) 56 else 68
        column.addView(figuresRow(
            formatMinutes(total) to "All time",
            formatMinutes(if (active == 0) 0 else total / active) to "Daily average",
            formatMinutes(days.values.maxOrNull() ?: 0) to "Best day",
        ), screen.fixed(height))
        column.addView(figuresRow(
            "${Tally.total(tally, Tally.DONE)}" to "Finished",
            "${Tally.total(tally, Tally.LEFT)}" to "Ended early",
            (best?.let { "$it:00" } ?: "–") to "Best hour",
        ), screen.fixed(height))
        val stopped = Tally.stopped(tally)
        val names = stopped.take(3).joinToString("   ·   ") { (name, count) ->
            val label = activity.apps.apps.firstOrNull { it.packageName == name }?.label ?: name.substringAfterLast('.')
            "$label $count"
        }
        column.addView(screen.tile(colors.surface).apply {
            addView(screen.caption(turnedAway(stopped.sumOf { it.second })))
            addView(screen.text(names.ifEmpty { "Nothing yet" }, Type.BODY, strong = true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(activity.dp(16), activity.dp(6), activity.dp(16), 0)
            }, MATCH, WRAP)
        }, screen.fixed(height))
    }

    private fun turnedAway(times: Int) = "Turned away $times ${if (times == 1) "time" else "times"}"

    private fun figuresRow(vararg cells: Pair<String, String>): View {
        val row = screen.row()
        for ((value, name) in cells) {
            val tile = screen.tile(colors.surface)
            tile.addView(screen.text(value, Type.BODY, strong = true).apply { maxLines = 1 })
            tile.addView(screen.caption(name).apply {
                maxLines = 1
                letterSpacing = 0.06f
                setPadding(0, activity.dp(6), 0, 0)
            })
            tile.contentDescription = "$name $value"
            row.addView(tile, screen.across(1f, row))
        }
        return row
    }
}

fun formatMinutes(minutes: Int) =
    if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"

/** The tower: one block for each day in a row, with the totals below. */
fun towerView(activity: BaseActivity, onBack: () -> Unit): View {
    val style = activity.style
    val colors = style.colors
    val days = History.byDay(activity.prefs.history())
    val streak = History.streak(days, LocalDate.now())
    val total = days.values.sum()
    val active = days.values.count { it > 0 }

    val sideways = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val column = style.column().apply {
        setBackgroundColor(colors.background)
        isClickable = true
        setPadding(style.edge, activity.dp(8), style.edge, style.edge)
    }
    column.addView(IconView(activity, Icon.BACK, colors.text).apply {
        background = style.pressable(colors.surface, activity.dp(22).toFloat())
        isFocusable = true
        contentDescription = "Back"
        setOnClickListener { onBack() }
    }, activity.dp(44), activity.dp(44))

    // On its side the tower stands to the left of its numbers.
    val body = style.column()
    column.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
    val numbers = if (sideways) style.column() else body
    val figures = Figures(activity, style, activity.prefs.clockStyle, colors.accent, tall = 96)
    figures.text = streak.toString()
    numbers.addView(figures, MATCH, activity.dp(if (sideways) 90 else 120))
    numbers.addView(style.label("Days in a row").apply { gravity = Gravity.CENTER }, MATCH, WRAP)
    val tower = Tower(activity, colors, streak)
    if (sideways) {
        body.orientation = LinearLayout.HORIZONTAL
        body.addView(tower, LinearLayout.LayoutParams(0, MATCH, 0.6f).apply { marginEnd = activity.dp(24) })
        body.addView(numbers, LinearLayout.LayoutParams(0, MATCH, 1f))
    } else {
        body.addView(
            tower,
            LinearLayout.LayoutParams(MATCH, 0, 1f).apply {
                topMargin = activity.dp(20)
                bottomMargin = activity.dp(16)
                marginStart = activity.dp(36)
                marginEnd = activity.dp(36)
            },
        )
    }

    fun stat(row: LinearLayout, value: String, caption: String) {
        row.addView(style.column().apply {
            gravity = Gravity.CENTER
            background = style.card(colors.surface)
            setPadding(0, activity.dp(14), 0, activity.dp(14))
            addView(style.text(value, Type.APP).apply { typeface = style.strong }, WRAP, WRAP)
            addView(style.label(caption), LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = activity.dp(6) })
        }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (row.childCount > 0) marginStart = activity.dp(GAP) })
    }
    val first = LinearLayout(activity)
    stat(first, formatMinutes(days.values.maxOrNull() ?: 0), "Best day")
    stat(first, formatMinutes(total), "Total time")
    numbers.addView(first, MATCH, WRAP)
    val second = LinearLayout(activity)
    stat(second, if (active == 0) "0" else "${total / active}", "Avg min / day")
    stat(second, "${History.tallest(days)}", "Tallest tower")
    numbers.addView(second, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP) })
    numbers.addView(
        style.text("A day with ${History.BRICK_MINUTES} minutes of focus adds a block.", Type.LABEL, colors.muted)
            .apply { gravity = Gravity.CENTER },
        LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(12) },
    )
    return column
}
