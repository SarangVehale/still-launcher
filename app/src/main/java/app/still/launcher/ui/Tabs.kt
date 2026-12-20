package app.still.launcher.ui

import app.still.launcher.core.Period
import app.still.launcher.core.ScreenTime
import android.view.HapticFeedbackConstants
import android.text.style.RelativeSizeSpan
import android.text.Spanned
import android.text.SpannableString
import android.annotation.SuppressLint
import android.text.TextUtils
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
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

    fun build(into: LinearLayout, editable: Boolean) {
        // A cover screen has no height to share out: the whole tab scrolls, not just the apps.
        val content = if (!screen.cover) into else screen.column().also { page ->
            val scroll = ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                addView(page, MATCH, WRAP)
            }
            screen.view.scrollable = scroll
            into.addView(scroll, MATCH, MATCH)
        }
        // Upright but wide, the two columns are equal: the list of essentials needs its room.
        val (left, right) = screen.columns(content, if (screen.sideways) 1.5f else 1f, 1f)
        val chosen = AppKey.resolveAll(prefs.allowed, activity.apps.apps)
        val across = if (screen.sideways) 5 else if (screen.wide) 3 else 4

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
        left.addView(screen.caption(if (editable) "Open during a block" else "Locked until the block ends"),
            screen.fixed(26, top = 0))
        if (screen.cover) {
            left.addView(grid, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP) })
        } else {
            val scroll = ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                addView(grid, MATCH, WRAP)
            }
            screen.view.scrollable = scroll
            left.addView(scroll, screen.share(1f))
        }

        val always = screen.row().apply {
            gravity = Gravity.CENTER_VERTICAL
            background = style.card(colors.surface)
            setPadding(activity.dp(20), 0, activity.dp(12), 0)
        }
        always.addView(
            screen.caption("Always").apply {
                gravity = Gravity.START
                maxLines = 1
            },
            LinearLayout.LayoutParams(0, WRAP, 1f),
        )
        for (app in activity.apps.always) {
            val side = activity.dp(if (screen.compact) 42 else 52)
            always.addView(screen.appIcon(app, activity.dp(if (screen.compact) 28 else 34)), side, side)
        }
        right.addView(always, screen.fixed(if (screen.compact) 56 else 72, top = screen.gap(right)))

        right.addView(keepOpen("Music stays open", activity.apps.music, prefs.music, editable, ::chooseMusic) {
            prefs.music = it
        },
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP) })
        right.addView(keepOpen("Banking stays open", activity.apps.bankingOpen, prefs.banking, editable, ::chooseBanking) { prefs.banking = it },
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP) })
        if (screen.wide) right.addView(View(activity), screen.share(1f, top = 0))
    }

    /** A kind of app that stays open, with the ones found on this phone named under it. */
    private fun keepOpen(
        title: String,
        found: List<AppEntry>,
        on: Boolean,
        editable: Boolean,
        /** Opens the list behind the row; the switch at the right end turns the whole row on or off. */
        pick: () -> Unit,
        save: (Boolean) -> Unit,
    ): View = screen.row().apply {
        val padding = activity.dp(if (screen.compact) 8 else 12)
        gravity = Gravity.CENTER_VERTICAL
        background = style.card(colors.surface)
        setPadding(activity.dp(20), padding, activity.dp(20), padding)
        val names = screen.column().apply {
            addView(style.text(title, Type.BODY).apply { typeface = style.strong })
            addView(style.text(found.joinToString(", ") { it.label }.ifEmpty { "None found" }, Type.LABEL, colors.muted)
                .apply {
                    maxLines = if (screen.compact) 1 else 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, activity.dp(4), 0, 0)
                })
        }
        addView(names, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = activity.dp(12) })
        val switch = Switch(activity, colors, on)
        // The switch sits in a wide target of its own, so that it is easy to hit.
        val target = FrameLayout(activity).apply {
            addView(switch, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
            setPadding(activity.dp(12), 0, 0, 0)
        }
        addView(target, activity.dp(76), activity.dp(56))
        val state = "$title, ${if (on) "on" else "off"}"
        fun tap(view: View, action: () -> Unit) {
            view.isFocusable = true
            view.setOnClickListener {
                Haptics.tap(it)
                if (editable) action() else activity.toast("Locked during a block")
            }
        }
        names.contentDescription = "Choose which apps"
        names.minimumHeight = activity.dp(TOUCH)
        target.contentDescription = state
        tap(names, pick)
        tap(target) {
            save(!on)
            activity.allowedChanged()
        }
    }

    /** The banking apps found on this phone; ticked ones stay open when banking is on. */
    private fun chooseBanking() {
        val apps = activity.apps.banking
        val message = if (apps.isEmpty()) "No banking apps found on this phone." else "Ticked apps open during a block."
        activity.sheet.custom("Banking apps", message, close = "Done") { column ->
            val off = prefs.bankingOff.toMutableSet()
            val list = screen.column().also { style.tile(it, vertical = 8) }
            for (app in apps) {
                fun label() = if (app.packageName !in off) style.withPoint(app.label) else app.label
                lateinit var button: TextView
                button = style.button(label(), Type.APP, colors.text) {
                    if (!off.remove(app.packageName)) off.add(app.packageName)
                    prefs.bankingOff = off.toList()
                    button.text = label()
                    button.isSelected = app.packageName !in off
                    activity.allowedChanged()
                }
                button.isSelected = app.packageName !in off
                list.addView(button, MATCH, WRAP)
            }
            if (apps.isNotEmpty()) column.addView(list, MATCH, WRAP)
        }
    }

    /** Ticks which audio apps the music switch keeps open. */
    private fun chooseMusic() {
        val apps = activity.apps.audio.distinctBy { it.packageName }
        val message = if (apps.isEmpty()) "No audio apps found on this phone." else "Ticked apps open during a block."
        activity.sheet.custom("Music", message, close = "Done") { column ->
            val picked = activity.apps.music.mapTo(LinkedHashSet()) { it.packageName }
            val list = screen.column().also { style.tile(it, vertical = 8) }
            for (app in apps) {
                fun label() = if (app.packageName in picked) style.withPoint(app.label) else app.label
                lateinit var button: TextView
                button = style.button(label(), Type.APP, colors.text) {
                    if (!picked.remove(app.packageName)) picked.add(app.packageName)
                    prefs.musicApps = picked.toList()
                    button.text = label()
                    button.isSelected = app.packageName in picked
                    activity.allowedChanged()
                }
                button.isSelected = app.packageName in picked
                list.addView(button, MATCH, WRAP)
            }
            if (apps.isNotEmpty()) column.addView(list, MATCH, WRAP)
        }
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
/**
 * One period at a time: its total and bars, then three figures and what the lock turned away,
 * all for that same period. Lifetime records live in the tower.
 */
class StatsTab(private val screen: HomeScreen) {
    private val activity = screen.activity
    private val colors = screen.colors
    private val style = screen.style

    private val chartHeight = 240
    private var screenView = true
    private var span = Period.Span.WEEK
    private var anchor: LocalDate? = null
    private var picked = -1

    fun build(content: LinearLayout) {
        // Too short a screen for it all at once: the tiles keep their size and the page scrolls.
        val into = if (!screen.tiny) content else screen.column().also { page ->
            val scroll = ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                addView(page, MATCH, WRAP)
            }
            screen.view.scrollable = scroll
            content.addView(scroll, MATCH, MATCH)
        }
        if (screenView) buildScreenTime(into) else buildFocus(into)
    }

    /** The chart's place: what is left of the screen, or a fixed height on a page that scrolls. */
    private fun chart() = if (screen.tiny) screen.fixed(chartHeight) else screen.share(1f)

    private fun buildFocus(content: LinearLayout) {
        val hours = screen.prefs.history()
        val days = History.byDay(hours)
        val today = LocalDate.now()
        val period = Period(span, minOf(anchor ?: today, today))
        val tally = Tally.during(screen.prefs.tally(), period)
        val (left, right) = screen.columns(content, 1.1f, 0.9f)
        val spans = spans()
        val hero = hero(period, hours, days, today)
        val figures = figures(tally, days, today)
        val stopped = turnedAway(tally)
        val why = reasons(period)
        val height = if (screen.compact) 60 else 76

        // Sideways, the chart has the left to itself and everything else stands beside it.
        if (screen.wide) {
            left.addView(hero, screen.share(1f, top = 0))
            right.addView(views(), screen.fixed(TOUCH, top = 0))
            right.addView(spans, screen.fixed(TOUCH))
            right.addView(figures, screen.share(1f))
            right.addView(stopped, screen.share(1f))
            why?.let { right.addView(it, screen.share(1f)) }
        } else {
            content.addView(views(), screen.fixed(TOUCH, top = 0))
            content.addView(spans, screen.fixed(TOUCH))
            content.addView(hero, chart())
            content.addView(figures, screen.fixed(height))
            content.addView(stopped, screen.fixed(height))
            why?.let { content.addView(it, screen.fixed(height)) }
        }
    }

    private fun buildScreenTime(content: LinearLayout) {
        val today = LocalDate.now()
        val period = Period(span, minOf(anchor ?: today, today))
        val record = activity.screenTimes
        if (!screen.prefs.screenTime || !record.allowed) {
            content.addView(views(), screen.fixed(TOUCH, top = 0))
            val off = !screen.prefs.screenTime
            content.addView(screen.tile(colors.surface) {
                if (off) activity.openSettings() else Access.USAGE.request(activity)
            }.apply {
                addView(screen.text(if (off) "Screen time is off" else "See your screen time", Type.APP, strong = true))
                addView(screen.text(
                    if (off) "Switch it on in Settings, under Friction and stats." else "Touch to give Still usage access.",
                    Type.BODY, colors.muted,
                ))
            }, chart())
            return
        }
        // Shows what is already recorded at once, and again when the newer reading is in.
        record.refresh { if (screenView) screen.render() }
        val days = record.days()
        val (left, right) = screen.columns(content, 1.1f, 0.9f)
        val hero = hero(period, ScreenTime.minutesByHour(days), ScreenTime.minutesByDay(days), today, screenTime = true)
        val used = mostUsed(days, period)
        if (screen.wide) {
            left.addView(hero, screen.share(1f, top = 0))
            right.addView(views(), screen.fixed(TOUCH, top = 0))
            right.addView(spans(), screen.fixed(TOUCH))
            right.addView(used, screen.share(1f))
        } else {
            content.addView(views(), screen.fixed(TOUCH, top = 0))
            content.addView(spans(), screen.fixed(TOUCH))
            content.addView(hero, chart())
            // As tall as its list; the chart takes the rest.
            content.addView(used, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(HomeScreen.GAP) })
        }
    }

    /** Screen time, or the focus blocks. */
    private fun views(): View = pill(listOf(true, false), screenView, { if (it) "Screen time" else "Focus" }) {
        screenView = it
        picked = -1
        screen.render()
    }

    /** The apps used longest in the period, each with a line showing its share of the longest. */
    private fun mostUsed(days: Map<LocalDate, ScreenTime.Day>, period: Period): View {
        val top = ScreenTime.top(days, period, when {
            activity.style.largeText -> 1
            screen.compact || screen.wide -> 3
            else -> 5
        })
        return screen.tile(colors.surface).apply {
            setPadding(0, activity.dp(14), 0, activity.dp(16))
            addView(screen.caption("Most used"))
            if (top.isEmpty()) addView(screen.text("Nothing recorded yet", Type.BODY, colors.muted), MATCH, WRAP)
            val longest = top.firstOrNull()?.second ?: 1
            for ((name, minutes) in top) {
                val label = activity.apps.apps.firstOrNull { it.packageName == name }?.label ?: appName(name)
                val row = screen.row().apply {
                    addView(screen.text(label, Type.BODY, strong = true).apply {
                        gravity = Gravity.START
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(0, WRAP, 1f))
                    addView(screen.text(formatMinutes(minutes), Type.BODY, colors.muted))
                }
                addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply {
                    topMargin = activity.dp(if (screen.compact) 4 else 8)
                    marginStart = activity.dp(18)
                    marginEnd = activity.dp(18)
                })
                val line = screen.row().apply {
                    weightSum = longest.toFloat()
                    addView(View(activity).apply { background = style.card(colors.accent, activity.dp(2).toFloat()) },
                        LinearLayout.LayoutParams(0, MATCH, minutes.toFloat()))
                }
                addView(line, LinearLayout.LayoutParams(MATCH, activity.dp(3)).apply {
                    topMargin = activity.dp(3)
                    marginStart = activity.dp(18)
                    marginEnd = activity.dp(18)
                })
            }
            contentDescription = "Most used: " + top.joinToString { (name, minutes) ->
                "${activity.apps.apps.firstOrNull { it.packageName == name }?.label ?: appName(name)} ${formatMinutes(minutes)}"
            }
        }
    }

    /** For an app with no launcher entry, or one since removed. */
    private fun appName(packageName: String): String = runCatching {
        val manager = activity.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName.substringAfterLast('.'))

    /** Day, Week, Month, Year in one pill. */
    private fun spans(): View = pill(Period.Span.entries, span, { it.title }) {
        span = it
        picked = -1
        screen.render()
    }

    private fun <T> pill(items: List<T>, current: T, title: (T) -> String, pick: (T) -> Unit): View = screen.row().apply {
        background = style.card(colors.surface, activity.dp(24).toFloat())
        val inset = activity.dp(4)
        // The whole height takes the touch; only the highlight is drawn inset.
        setPadding(inset, 0, inset, 0)
        for (item in items) {
            val selected = item == current
            addView(screen.text(title(item), Type.BODY, if (selected) colors.surface else colors.muted, true).apply {
                activity.style.capped(this, Type.BODY)
                maxLines = 1
                if (selected) background = InsetDrawable(style.card(colors.text, activity.dp(20).toFloat()), 0, inset, 0, inset)
                isSelected = selected
                isFocusable = true
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    pick(item)
                }
            }, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
    }

    private fun hero(
        period: Period,
        hours: Map<LocalDateTime, Int>,
        days: Map<LocalDate, Int>,
        today: LocalDate,
        screenTime: Boolean = false,
    ): View {
        val values = period.bars(hours, days)
        val total = period.minutes(days)
        val now = period.barOf(LocalDateTime.now())
        val tile = screen.tile(colors.surface)

        fun step(delta: Long) {
            anchor = period.shifted(delta, today).anchor
            picked = -1
            screen.render()
        }
        fun arrow(label: String, delta: Long, description: String) =
            style.button(label, Type.APP) { step(delta) }.apply {
                gravity = Gravity.CENTER
                contentDescription = description
                // There is nothing to see in the future.
                if (delta > 0 && today in period) {
                    isEnabled = false
                    alpha = 0.25f
                }
            }
        tile.addView(screen.row().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(arrow("‹", -1, "Earlier"), activity.dp(56), MATCH)
            addView(screen.caption(title(period, today)), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(arrow("›", 1, "Later"), activity.dp(56), MATCH)
        }, LinearLayout.LayoutParams(MATCH, activity.dp(TOUCH)).apply { topMargin = activity.dp(4) })

        tile.addView(screen.text(large(total), if (screen.compact) Type.TITLE else Type.NUMERAL, strong = true)
            .apply { maxLines = 1 }, MATCH, WRAP)
        val detail = screen.text("", Type.LABEL, colors.muted)
        tile.addView(detail, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(2) })

        // A month of focus is a calendar of stamps; everything else is bars.
        val calendar = !screenTime && period.span == Period.Span.MONTH
        val bars = Bars(activity, colors)
        val stamps = Stamps(activity, colors)
        val chart: View = if (calendar) stamps else bars
        fun describe() {
            detail.text = when {
                picked in values.indices -> "${barName(period, picked)}  ·  ${formatMinutes(values[picked])}"
                days.isEmpty() -> if (screenTime) "Reading your screen time" else "Finish a block and it shows here."
                total == 0 -> (if (screenTime) "Nothing recorded for this " else "No focus in this ") +
                    period.span.title.lowercase()
                period.span == Period.Span.DAY -> "Touch a bar to see its hour"
                screenTime && days.keys.min() > period.first ->
                    "${formatMinutes(period.average(days))} a day, recorded from ${format(days.keys.min(), "d MMM")}"
                screenTime -> "${formatMinutes(period.average(days))} a day"
                else -> "${formatMinutes(period.average(days))} on a focus day"
            }
            chart.contentDescription = "${title(period, today)}, ${formatMinutes(total)}. ${detail.text}"
        }
        val mark = if (picked in values.indices) picked else now
        val pick = { index: Int ->
            picked = index
            if (calendar) stamps.mark(index) else bars.mark(index)
            describe()
        }
        if (calendar) {
            stamps.show(values, period.first.dayOfWeek.value - 1, History.BRICK_MINUTES, mark)
            stamps.onPick = pick
        } else {
            bars.show(values, mark, labels(period))
            bars.onPick = pick
        }
        describe()
        tile.addView(chart, screen.share(1f, top = if (screen.compact) 8 else 18).apply {
            marginStart = activity.dp(18)
            marginEnd = activity.dp(18)
            bottomMargin = activity.dp(14)
        })
        return tile
    }

    private fun figures(tally: Map<String, Int>, days: Map<LocalDate, Int>, today: LocalDate): View {
        val row = screen.row()
        fun add(value: Int, name: String, onClick: (() -> Unit)? = null) {
            val tile = screen.tile(colors.surface, onClick)
            tile.addView(screen.text("$value", Type.APP, strong = true))
            tile.addView(screen.caption(name).apply {
                maxLines = 1
                letterSpacing = 0.06f
                setPadding(0, activity.dp(4), 0, 0)
            })
            tile.contentDescription = if (onClick == null) "$name $value" else "Streak $value, open the tower"
            row.addView(tile, screen.across(1f, row))
        }
        add(Tally.total(tally, Tally.DONE), "Finished")
        add(Tally.total(tally, Tally.LEFT), "Left early")
        // The streak is about now, whatever period is on show; it opens the tower.
        add(History.streak(days, today), "Streak ›") { activity.openTower() }
        return row
    }

    /** What you said an app was for, newest first; nothing at all if no one was asked. */
    private fun reasons(period: Period): View? {
        val zone = java.time.ZoneId.systemDefault()
        val given = screen.prefs.reasons().filter {
            java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() in period
        }.asReversed()
        if (given.isEmpty()) return null
        val names = given.take(3).joinToString("   ·   ") { reason ->
            val name = AppKey.packageOf(reason.key)
            val label = activity.apps.apps.firstOrNull { it.packageName == name }?.label ?: name.substringAfterLast('.')
            "$label: ${reason.text}"
        }
        return screen.tile(colors.surface).apply {
            addView(screen.caption("Opened for, ${given.size} ${if (given.size == 1) "time" else "times"}"))
            addView(screen.text(names, Type.BODY, strong = true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(activity.dp(16), activity.dp(6), activity.dp(16), 0)
            }, MATCH, WRAP)
        }
    }

    private fun turnedAway(tally: Map<String, Int>): View {
        val stopped = Tally.stopped(tally)
        val times = stopped.sumOf { it.second }
        val names = stopped.take(3).joinToString("   ·   ") { (name, count) ->
            val label = activity.apps.apps.firstOrNull { it.packageName == name }?.label ?: name.substringAfterLast('.')
            "$label $count"
        }
        return screen.tile(colors.surface).apply {
            addView(screen.caption("Turned away $times ${if (times == 1) "time" else "times"}"))
            addView(screen.text(names.ifEmpty { "Nothing to turn away" }, Type.BODY, strong = true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(activity.dp(16), activity.dp(6), activity.dp(16), 0)
            }, MATCH, WRAP)
        }
    }

    private fun format(day: LocalDate, pattern: String) = day.format(DateTimeFormatter.ofPattern(pattern))

    private fun title(period: Period, today: LocalDate): String = when (period.span) {
        Period.Span.DAY -> when (period.first) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> format(period.first, "EEE d MMM")
        }
        Period.Span.WEEK -> when {
            today in period -> "This week"
            today.minusWeeks(1) in period -> "Last week"
            else -> "${format(period.first, "d MMM")} to ${format(period.last, "d MMM")}"
        }
        Period.Span.MONTH -> format(period.first, "MMMM yyyy")
        Period.Span.YEAR -> period.first.year.toString()
    }

    private fun barName(period: Period, index: Int): String = when (period.span) {
        Period.Span.DAY -> "$index:00 to ${index + 1}:00"
        Period.Span.WEEK, Period.Span.MONTH -> format(period.first.plusDays(index.toLong()), "EEE d MMM")
        Period.Span.YEAR -> format(period.first.plusMonths(index.toLong()), "MMMM")
    }

    /** A few marks under the bars; the rest are left blank. */
    private fun labels(period: Period): List<String> = when (period.span) {
        Period.Span.DAY -> List(24) { if (it % 6 == 0) "$it" else "" }
        Period.Span.WEEK -> List(7) { format(period.first.plusDays(it.toLong()), "EEEEE") }
        Period.Span.MONTH -> List(period.last.dayOfMonth) { if (it % 7 == 0) "${it + 1}" else "" }
        Period.Span.YEAR -> List(12) { format(period.first.plusMonths(it.toLong()), "MMMMM") }
    }

    /** The total with its units set small beside the figures. */
    private fun large(minutes: Int): CharSequence {
        val text = SpannableString(formatMinutes(minutes))
        for (unit in Regex("[a-z]+").findAll(text)) {
            text.setSpan(RelativeSizeSpan(0.5f), unit.range.first, unit.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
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

    val sideways = activity.resources.configuration.sideways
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
    }, activity.dp(TOUCH), activity.dp(TOUCH))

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
