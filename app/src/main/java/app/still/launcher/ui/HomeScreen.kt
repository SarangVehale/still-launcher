package app.still.launcher.ui

import android.annotation.SuppressLint
import app.still.launcher.core.ScreenShape
import android.graphics.Rect
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import app.still.launcher.block.Blocks
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.ExitRule
import app.still.launcher.core.FocusSession
import app.still.launcher.core.History
import app.still.launcher.core.Sound
import app.still.launcher.data.Prefs
import java.time.LocalDate
import java.time.LocalTime
import java.util.Date
import java.util.Locale

enum class Tab(val title: String, val icon: Icon) {
    HOME("Home", Icon.HOME),
    SESSION("Focus", Icon.TIMER),
    ALLOWED("Allowed", Icon.BAG),
    ROUTINES("Routines", Icon.ROUTINE),
    STATS("Stats", Icon.STATS),
}

/**
 * The home screen: a top bar, one of the tabs and a floating bar to switch between them,
 * stacked when upright and side by side when the phone is turned.
 * While a session runs, the whole of it is replaced by the locked screen.
 * Views are rebuilt on each change of state and are cheap to build.
 */
class HomeScreen(val activity: HomeActivity) {
    val style = activity.style
    val colors = style.colors
    val prefs get() = activity.prefs

    val view = GestureLayout(activity, activity::onSwipe)

    var tab = Tab.HOME
        private set

    private val allowedTab = AllowedTab(this)
    private val routinesTab = RoutinesTab(this)
    private val statsTab = StatsTab(this)

    /** Short screens get smaller fixed rows so that the tiles keep their shape. */
    val compact get() = activity.resources.configuration.screenHeightDp < 700

    /** Too short upright for a second line in the small tiles. */
    val tiny get() = !sideways && activity.resources.configuration.screenHeightDp < 600

    /** As little room as a flip phone's outer screen: only the essentials fit. */
    val cover get() = !wide && activity.resources.configuration.screenHeightDp < COVER_DP

    /** The phone is on its side. */
    val sideways get() = activity.resources.configuration.sideways

    /** Half folded with the hinge side to side: the top half stands up, the bottom lies flat. */
    private val tabletop get() = activity.posture == ScreenShape.Posture.TABLETOP

    /** Room for two columns: a phone on its side, or a screen as wide as an unfolded one or a tablet. */
    val wide get() = sideways || activity.resources.configuration.screenWidthDp >= WIDE_DP

    /**
     * Two columns side by side when the phone is on its side, and [content] twice when it is
     * upright. Upright, things appear in the order they are added; sideways, each in its column.
     */
    fun columns(content: LinearLayout, left: Float = 1f, right: Float = 1f): Pair<LinearLayout, LinearLayout> {
        if (!wide) return content to content
        content.orientation = LinearLayout.HORIZONTAL
        val first = column()
        val second = column()
        var shares = left to right
        if (activity.posture == ScreenShape.Posture.BOOK) {
            // The gap goes on the hinge; the bar down the left takes its width from the first.
            val half = activity.resources.configuration.screenWidthDp / 2f - GAP / 2f
            val edge = style.edge / activity.resources.displayMetrics.density
            shares = (half - edge - RAIL_DP - GAP) to (half - edge)
        }
        content.addView(first, across(shares.first, content))
        content.addView(second, across(shares.second, content))
        return first to second
    }

    /** The space above the next thing in [column]: none for the first. */
    fun gap(column: LinearLayout) = if (column.childCount == 0) 0 else GAP

    /**
     * Weights that put the space between two parts on the hinge, which is across the middle of
     * the window, given the height in dp of what stands above the first and below the second.
     */
    private fun halves(above: Int, below: Int): Pair<Float, Float> {
        val density = activity.resources.displayMetrics.density
        var height = activity.resources.configuration.screenHeightDp.toFloat()
        var hinge = height / 2
        val window = activity.window.decorView.height
        if (view.height > 0 && window > 0) {
            val at = IntArray(2).also(view::getLocationInWindow)
            height = view.height / density
            hinge = (window / 2f - at[1]) / density
        }
        val gap = GAP / 2f
        return (hinge - above - gap).coerceAtLeast(1f) to (height - hinge - below - gap).coerceAtLeast(1f)
    }

    private var battery: TextView? = null
    private var percent = -1

    // Parts of the running session that change every second.
    private var timeFigures: Figures? = null
    private var secondFigures: Figures? = null
    private var periodLabel: TextView? = null

    /** The sideways desk view is on show: the system bars are put away for it. */
    var desk = false
        private set
    private var deskView: View? = null
    private var progress: Figures? = null

    fun show(next: Tab) {
        if (next == tab) return
        tab = next
        render()
        activity.retick()
    }

    fun render() {
        if (view.touching) {
            view.pending = ::render
            return
        }
        clock = null
        view.scrollable = null
        battery = null
        timeFigures = null
        secondFigures = null
        periodLabel = null
        deskView = null
        progress = null
        val now = System.currentTimeMillis()
        val session = prefs.session(now)
        // Sideways, a block is a desk clock. A break is one too on a charger; otherwise
        // it gives the tabs back.
        desk = sideways && session != null && (!session.isOpen(now) || activity.plugged)
        val content = when {
            session != null && desk -> deskScreen(session, now)
            session != null && !session.isOpen(now) -> locked(session)
            else -> tabs(session, now)
        }
        view.removeAllViews()
        view.addView(content, MATCH, MATCH)
        holdForMenu(content)
        if (session != null) update(session, now)
        showBattery()
        activity.fitSystemBars()
    }

    // --- Parts shared by the tabs ---

    fun column() = style.column()

    fun row() = LinearLayout(activity)

    /** Fills the given share of a column's height. */
    fun share(weight: Float, top: Int = GAP) =
        LinearLayout.LayoutParams(MATCH, 0, weight).apply { topMargin = activity.dp(top) }

    /** Fills the given share of a row's width. */
    fun across(weight: Float, row: ViewGroup) = LinearLayout.LayoutParams(0, MATCH, weight).apply {
        if (row.childCount > 0) marginStart = activity.dp(GAP)
    }

    fun fixed(height: Int, top: Int = GAP) =
        LinearLayout.LayoutParams(MATCH, activity.dp(height)).apply { topMargin = activity.dp(top) }

    /** A rounded, centred tile; tappable when [onClick] is given. */
    fun tile(fill: Int = colors.raised, onClick: (() -> Unit)? = null) = column().apply {
        gravity = Gravity.CENTER
        if (onClick == null) {
            background = style.card(fill)
        } else {
            background = if (fill == colors.text) style.card(fill) else style.pressable(fill)
            isFocusable = true
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
        }
    }

    fun text(value: CharSequence, size: Float, color: Int = colors.text, strong: Boolean = false) =
        style.text(value, size, color).apply {
            gravity = Gravity.CENTER
            if (strong) typeface = style.strong
        }

    fun caption(value: String, color: Int = colors.muted) = style.label(value, color).apply {
        gravity = Gravity.CENTER
    }

    fun figures(color: Int = colors.text, tall: Int = 112) =
        Figures(activity, style, prefs.clockStyle, color, tall)

    fun time(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    // --- Shell ---

    private fun frame() = column().apply {
        setPadding(style.edge, activity.dp(8), style.edge, activity.dp(8))
    }

    private fun shown() = Tab.entries.filter {
        (it != Tab.ROUTINES || prefs.routinesShown) && (it != Tab.ALLOWED || prefs.allowedShown)
    }

    private fun tabs(session: FocusSession?, now: Long): View {
        if (tab !in shown()) tab = Tab.HOME
        val frame = frame()
        frame.addView(topBar(), fixed(40, top = 0))
        if (tab == Tab.HOME) notice()?.let { frame.addView(it, fixed(36)) }
        val content = column()
        when (tab) {
            Tab.HOME -> homeTab(content)
            Tab.SESSION -> sessionTab(content, session, now)
            Tab.ALLOWED -> allowedTab.build(content, editable = session == null)
            Tab.ROUTINES -> routinesTab.build(content)
            Tab.STATS -> statsTab.build(content)
        }
        frame.addView(content, share(1f))
        if (!wide) {
            frame.addView(navigation(), fixed(if (compact) 52 else 62))
            return frame
        }
        // On its side there is no height to spare: the bar stands along the left.
        frame.setPadding(0, activity.dp(6), style.edge, activity.dp(6))
        return row().apply {
            addView(navigation(), LinearLayout.LayoutParams(activity.dp(RAIL_DP), MATCH).apply {
                setMargins(style.edge, activity.dp(6), activity.dp(GAP), activity.dp(6))
            })
            addView(frame, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
    }

    private fun pill() = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = style.card(colors.surface, activity.dp(20).toFloat())
        setPadding(activity.dp(4), 0, activity.dp(4), 0)
    }

    private fun topBar(): View {
        val bar = FrameLayout(activity)
        val days = History.byDay(prefs.history())
        val streak = History.streak(days, LocalDate.now())

        val tower = pill().apply {
            setPadding(activity.dp(14), 0, activity.dp(16), 0)
            addView(View(activity).apply {
                setBackgroundColor(if (streak > 0) colors.accent else colors.muted)
            }, activity.dp(10), activity.dp(10))
            addView(text("$streak", Type.BODY, strong = true).apply { setPadding(activity.dp(8), 0, 0, 0) })
            isFocusable = true
            contentDescription = "Tower: $streak ${if (streak == 1) "day" else "days"} in a row"
            setOnClickListener { activity.openTower() }
        }
        bar.addView(tower, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.START))
        bar.addView(Wordmark(activity, colors), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))

        val count = prefs.parachutes().count
        val right = pill().apply {
            fun part(icon: Icon, label: String, description: String, action: () -> Unit) {
                addView(row().apply {
                    gravity = Gravity.CENTER
                    isFocusable = true
                    contentDescription = description
                    setOnClickListener { action() }
                    addView(IconView(activity, icon, colors.text, 18), activity.dp(28), MATCH)
                    if (label.isNotEmpty()) addView(text(label, Type.BODY, strong = true))
                    setPadding(activity.dp(6), 0, activity.dp(6), 0)
                }, WRAP, MATCH)
            }
            part(Icon.PARACHUTE, "$count", "$count parachutes") { activity.explainParachutes() }
            part(Icon.SETTINGS, "", "Settings") { activity.openSettings() }
        }
        bar.addView(right, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.END))
        return bar
    }

    private fun navigation() = row().apply {
        if (wide) orientation = LinearLayout.VERTICAL
        background = style.card(colors.surface, style.radius)
        for (item in shown()) {
            val selected = item == tab
            val cell = column().apply {
                gravity = Gravity.CENTER
                isFocusable = true
                isSelected = selected
                contentDescription = item.title
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    show(item)
                }
            }
            val icon = IconView(activity, item.icon, if (selected) colors.surface else colors.text, 20)
            if (selected) icon.background = style.shape(colors.text, activity.dp(15).toFloat())
            cell.addView(icon, activity.dp(52), activity.dp(if (compact) 26 else 30))
            if (!compact) {
                cell.addView(text(item.title, Type.LABEL, if (selected) colors.text else colors.muted, selected).apply {
                    maxLines = 1
                    setPadding(0, activity.dp(4), 0, 0)
                })
            }
            addView(cell, if (wide) LinearLayout.LayoutParams(MATCH, 0, 1f) else LinearLayout.LayoutParams(0, MATCH, 1f))
        }
    }

    // --- Home tab ---

    private var clock: Figures? = null

    /** One thing still to set up, above the clock so that nothing moves around inside it. */
    private fun notice(): View? {
        val (words, action) = when {
            prefs.session()?.paused == true -> "Block paused: tap to resume" to { show(Tab.SESSION) }
            !activity.isDefaultHome -> "Set Still as your home app" to activity::requestDefault
            !Blocks.usageAllowed(activity) -> "Phone lock: allow usage access" to activity::openLockSettings
            else -> return null
        }
        return text(style.withPoint(words), Type.LABEL).apply {
            background = style.pressable(colors.surface, activity.dp(18).toFloat())
            isFocusable = true
            setOnClickListener { action() }
        }
    }

    /** The time, your calendar and any widgets, and your apps in a dock under the thumb. */
    private fun homeTab(content: LinearLayout) {
        // Unfolded and upright, the columns sit above a dock that needs the whole width.
        val unfolded = wide && !sideways
        val body = if (unfolded) row().also { content.addView(it, share(1f, top = 0)) } else content
        val (left, right) = columns(body, 0.85f, 1.15f)
        val hero = tile(colors.surface) { activity.openClock() }
        val time = figures(tall = 76)
        clock = time
        hero.addView(time, share(1f, top = 12).apply {
            marginStart = activity.dp(20)
            marginEnd = activity.dp(20)
        })
        hero.addView(statusLine(home = true),
            LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(12) })
        // Half folded, the clock has the upright half to itself.
        val (upper, lower) = halves(
            above = TOP_DP + if (notice() != null) NOTICE_DP else 0,
            below = if (compact) 66 else 76,
        )
        left.addView(hero, when {
            wide || cover -> share(1f, top = 0)
            tabletop -> share(upper, top = 0)
            else -> fixed(if (compact) 108 else 160, top = 0)
        })
        updateClock()
        if (cover) {
            content.addView(dock(locked = false, home = true), fixed(48))
            return
        }

        val widget = activity.widgets.current()
        val panel = if (widget == null) {
            agenda.build()
        } else {
            WidgetFrame(activity).apply {
                background = style.card(colors.surface)
                clipToOutline = true
                addView(activity.widgets.view(widget), MATCH, MATCH)
            }
        }
        val dockRoom = if (compact) 54 else 66
        right.addView(panel, share(if (tabletop && !wide) lower - dockRoom else 2f, top = gap(right)))
        (if (unfolded) content else left).addView(dock(locked = false, home = true), fixed(if (compact) 48 else 60))
    }

    private val agenda = AgendaCard(this)

    val agendaExpires get() = if (activity.widgets.current() == null) agenda.expires else Long.MAX_VALUE

    fun updateClock() {
        val pattern = if (DateFormat.is24HourFormat(activity)) "HH:mm" else "h:mm"
        clock?.text = DateFormat.format(pattern, System.currentTimeMillis()).toString()
    }

    // --- Session tab ---

    private var minutesShown: Figures? = null

    private fun sessionTab(content: LinearLayout, session: FocusSession?, now: Long) {
        val resting = session != null
        val hero = tile(colors.surface)
        val figures = figures()
        minutesShown = figures
        hero.addView(figures, share(1f, top = 0).apply {
            marginStart = activity.dp(20)
            marginEnd = activity.dp(20)
        })

        if (session != null) {
            // A break or a pause: everything is open until the block goes on.
            timeFigures = figures(colors.accent)
            periodLabel = caption(periodName(session, now))
            figures.visibility = View.GONE
            hero.addView(timeFigures, 0, share(1f, top = 0))
            hero.addView(periodLabel, LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(14) })
            content.addView(hero, share(1f, top = 0))
            content.addView(timerButtons(session, end = true), fixed(60))
            return
        }
        if (cover) {
            endsLabel = caption("")
            hero.addView(endsLabel, LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(8) })
            content.addView(hero, share(1f, top = 0))
            content.addView(lengths(), fixed(52))
            content.addView(SlideControl(activity, style, "Slide to start", Icon.PLAY) { activity.startSession() },
                fixed(54))
            showMinutes()
            return
        }
        val (left, right) = columns(content, 0.9f, 1.1f)
        endsLabel = caption("")
        hero.addView(endsLabel, LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(14) })
        val slide = if (compact) 54 else 68
        val (upper, lower) = halves(above = TOP_DP, below = slide + if (compact) 72 else 82)
        left.addView(hero, share(when {
            wide -> 1f
            tabletop -> upper
            tiny -> 0.26f
            else -> 0.36f
        }, top = 0))

        val choose = row()
        choose.addView(chooser(), across(1f, choose))
        choose.addView(lengthStrip(), LinearLayout.LayoutParams(activity.dp(if (compact) 60 else 74), MATCH).apply {
            marginStart = activity.dp(GAP)
        })
        right.addView(choose, share(when {
            wide -> 1f
            tabletop -> lower
            else -> 0.64f
        }, top = gap(right)))

        left.addView(SlideControl(activity, style, "Slide to start", Icon.PLAY) { activity.startSession() },
            fixed(slide))
        showMinutes()
    }

    /** The cover screen's choice of lengths: one row, without the wheel. */
    private fun lengths(): View = row().apply {
        val pomodoro = prefs.pomodoro
        fun add(figure: String, description: String, selected: Boolean, action: () -> Unit) {
            val choice = tile(if (selected) colors.text else colors.surface, action).apply {
                addView(text(figure, Type.APP, if (selected) colors.surface else colors.text, strong = true))
                isSelected = selected
                contentDescription = description
            }
            addView(choice, across(1f, this))
        }
        add("P${prefs.pomodoroWork}", "Pomodoro, ${prefs.pomodoroWork} minutes", pomodoro) {
            prefs.pomodoro = true
            prefs.until = false
            render()
        }
        for ((minutes, figure) in listOf(15 to "15", 45 to "45", 180 to "3 h")) {
            val chosen = !pomodoro && !prefs.until && prefs.minutes == minutes
            add(figure, "$minutes minutes", chosen) { setMinutes(minutes) }
        }
    }

    /** A new length chosen on the strip, starting from the one on show. */
    private fun stepMinutes(delta: Int) {
        if (prefs.pomodoro) prefs.minutes = prefs.pomodoroWork
        prefs.pomodoro = false
        prefs.until = false
        prefs.minutes += delta
        showMinutes()
    }

    /** The upright wheel for any length, with buttons for five minutes more or less. */
    private fun lengthStrip(): View = column().apply {
        val wheel = Wheel(activity, colors, vertical = true, "Block length", ::stepMinutes).apply {
            background = style.card(colors.surface)
            onRelease = ::render
        }
        addView(wheel, share(1f, top = 0))
        val buttons = column().apply { background = style.card(colors.surface) }
        for ((icon, delta) in listOf(Icon.UP to 5, Icon.DOWN to -5)) {
            buttons.addView(IconView(activity, icon, colors.text, 20).apply {
                background = style.pressable(colors.surface)
                isFocusable = true
                contentDescription = if (delta > 0) "Five minutes more" else "Five minutes less"
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    // To the next five, so that the figures stay round.
                    val from = if (prefs.pomodoro) prefs.pomodoroWork else prefs.minutes
                    val to = if (delta > 0) from / 5 * 5 + 5 else (from + 4) / 5 * 5 - 5
                    stepMinutes(to - from)
                    render()
                }
            }, share(1f, top = 0))
        }
        addView(buttons, fixed(if (compact) 80 else 112))
    }

    private var endsLabel: TextView? = null

    /** The status bar is away, so the time has to be said here. */
    private fun clockHere() = prefs.hideStatusBar || desk

    private fun statusLine(home: Boolean = false): View {
        val line = row().apply { gravity = Gravity.CENTER }
        if (prefs.completedNotice) {
            line.addView(caption("Block complete").apply { text = style.withPoint("BLOCK COMPLETE") })
            return line
        }
        fun add(view: TextView) {
            view.typeface = style.strong
            view.letterSpacing = 0.12f
            view.isAllCaps = true
            line.addView(view)
        }
        // With the date off the status bar still tells the time, unless it is hidden.
        if (prefs.showDate || clockHere()) {
            add(TextClock(activity).apply {
                style.apply(this, Type.LABEL, colors.muted)
                // Home already shows the time in large figures.
                val date = if (prefs.showDate) "EEE d MMM" else ""
                val joined = if (date.isEmpty()) "" else "$date  ·  "
                format12Hour = if (home) date else "${joined}h:mm"
                format24Hour = if (home) date else "${joined}H:mm"
                if (home) {
                    isFocusable = true
                    setOnClickListener { activity.openCalendar() }
                }
            })
        }
        if (prefs.showBattery) {
            battery = style.text("", Type.LABEL, colors.muted).also(::add)
        }
        if (home) {
            activity.nextAlarm()?.let { add(style.text("  ·  Alarm $it", Type.LABEL, colors.muted)) }
        }
        return line
    }

    private fun showMinutes() {
        val figures = minutesShown ?: return
        activity.followEndTime()
        figures.text = time(if (prefs.pomodoro) prefs.pomodoroWork else prefs.minutes)
        figures.contentDescription =
            if (prefs.pomodoro) "Pomodoro" else "${prefs.minutes} minutes"
        val length = if (prefs.pomodoro) {
            FocusSession.pomodoroMinutes(prefs.pomodoroWork, prefs.pomodoroRest, prefs.pomodoroCycles)
        } else {
            prefs.minutes
        }
        val end = Date(System.currentTimeMillis() + length * FocusSession.MINUTE)
        endsLabel?.text = "Ends ${DateFormat.getTimeFormat(activity).format(end)}".uppercase()
    }

    private fun setMinutes(value: Int) {
        prefs.until = false
        prefs.minutes = value
        prefs.pomodoro = false
        render()
    }

    /** Pomodoro first and largest, then four plain lengths. */
    private fun chooser(): View {
        val pomodoro = prefs.pomodoro
        val chosen = if (pomodoro || prefs.until) 0 else prefs.minutes
        val tomato = tile(if (pomodoro) colors.text else colors.surface) {
            prefs.pomodoro = true
            prefs.until = false
            render()
        }.apply {
            val ink = if (pomodoro) colors.surface else colors.text
            isSelected = pomodoro
            contentDescription = "Pomodoro, ${prefs.pomodoroWork} minutes"
            addView(row().apply {
                gravity = Gravity.CENTER
                addView(IconView(activity, Icon.TOMATO, colors.accent, 26), activity.dp(34), activity.dp(34))
                addView(text("${prefs.pomodoroWork}", if (compact) Type.TITLE else Type.NUMERAL, ink, strong = true).apply {
                    setPadding(activity.dp(8), 0, 0, 0)
                })
            })
            if (!tiny) {
                addView(text("Pomodoro", Type.BODY, ink, strong = true).apply { setPadding(0, activity.dp(6), 0, 0) })
            }
            if (!compact) {
                addView(text("${prefs.pomodoroCycles} rounds  ·  ${prefs.pomodoroRest} min breaks", Type.LABEL, ink).apply {
                    alpha = 0.7f
                    setPadding(0, activity.dp(4), 0, 0)
                })
            }
        }
        fun preset(row: LinearLayout, figure: String, unit: String, selected: Boolean, action: () -> Unit) {
            val tile = tile(if (selected) colors.text else colors.surface, action).apply {
                val ink = if (selected) colors.surface else colors.text
                addView(text(figure, if (compact) Type.APP else Type.TITLE, ink, strong = true))
                // On a tiny screen the figure stands alone; the description still says its unit.
                if (!tiny) {
                    addView(text(unit, Type.LABEL, ink).apply { setPadding(0, activity.dp(if (compact) 1 else 4), 0, 0) })
                }
                isSelected = selected
                contentDescription = "$figure $unit"
            }
            row.addView(tile, across(1f, row))
        }
        val first = row()
        preset(first, if (tiny) "15 m" else "15", "Minutes", chosen == 15) { setMinutes(15) }
        preset(first, if (tiny) "45 m" else "45", "Minutes", chosen == 45) { setMinutes(45) }
        val second = row()
        preset(second, if (tiny) "3 h" else "3", "Hours", chosen == 180) { setMinutes(180) }
        preset(second, time(prefs.customEnd), "End at", !pomodoro && prefs.until) { activity.chooseEndTime() }
        return column().apply {
            addView(tomato, share(1.5f, top = 0))
            addView(first, share(1f))
            addView(second, share(1f))
        }
    }

    // --- Dock ---

    /**
     * Search and a row of icons, with the phone apart. On home the icons are your dock apps;
     * during a block they are the apps that stay open.
     */
    private fun dock(locked: Boolean, home: Boolean = false): View {
        val apps = activity.apps.apps
        val always = activity.apps.always
        val phone = always.firstOrNull()
        val chosen = if (home) AppKey.resolveAll(prefs.favorites, apps) else always.drop(1) + activity.allowedApps()
        val shown = chosen.distinct().filter { it.key != phone?.key }
        val side = activity.dp(if (compact) 30 else 34)
        val cell = activity.dp(if (compact) 40 else 46)

        val icons = row().apply { gravity = Gravity.CENTER_VERTICAL }
        icons.addView(IconView(activity, Icon.SEARCH, colors.text, 20).apply {
            isFocusable = true
            contentDescription = if (locked) "Search allowed apps" else "Search apps"
            setOnClickListener { activity.openSearch() }
        }, cell, MATCH)
        for (app in shown) icons.addView(appIcon(app, side), cell, MATCH)
        if (home && shown.size < Prefs.DOCK && activity.apps.loaded) {
            icons.addView(text("+", Type.APP, colors.muted).apply {
                isFocusable = true
                contentDescription = "Add an app to the dock"
                setOnClickListener { activity.addFavorite() }
            }, cell, MATCH)
        }

        val scroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(icons, WRAP, MATCH)
        }
        val round = activity.dp(30).toFloat()
        val holder = FrameLayout(activity).apply {
            background = style.card(colors.surface, round)
            setPadding(activity.dp(8), 0, activity.dp(8), 0)
            addView(scroll, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.CENTER))
        }
        return row().apply {
            gravity = Gravity.CENTER
            addView(holder, LinearLayout.LayoutParams(0, MATCH, 1f))
            if (phone != null) {
                val button = appIcon(phone, side).apply { background = style.card(colors.surface, round) }
                addView(button, LinearLayout.LayoutParams(activity.dp(if (compact) 48 else 56), MATCH).apply {
                    marginStart = activity.dp(GAP)
                })
            }
        }
    }

    /** An app's icon in a touch target; tap opens, touch and hold shows its menu. */
    fun appIcon(app: AppEntry, side: Int): FrameLayout = FrameLayout(activity).apply {
        val icon = ImageView(activity).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        activity.bindIcon(icon, app, side, plain = colors.text.takeIf { prefs.plainIcons })
        addView(icon, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
        isFocusable = true
        contentDescription = app.label
        setOnClickListener { open(app, it) }
        setOnLongClickListener {
            activity.showAppMenu(app)
            true
        }
    }

    fun open(app: AppEntry, from: View) {
        from.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val bounds = Rect()
        from.getGlobalVisibleRect(bounds)
        activity.launch(app, bounds)
    }

    // --- Locked ---

    private fun locked(session: FocusSession): View {
        if (cover) return coverScreen(session)
        if (activity.posture != ScreenShape.Posture.FLAT) return halfScreen(session)
        val frame = frame()
        frame.addView(FrameLayout(activity).apply {
            addView(Wordmark(activity, colors), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        }, fixed(40, top = 0))
        val body = column()
        frame.addView(body, share(1f))

        val hero = tile(colors.surface)
        val hours = figures()
        timeFigures = hours
        hero.addView(hours, share(1f, top = 0).apply {
            marginStart = activity.dp(20)
            marginEnd = activity.dp(20)
        })
        hero.addView(statusLine(), LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(14) })
        body.addView(hero, share(0.34f, top = 0))

        val middle = row()
        val seconds = tile(colors.surface)
        val inset = if (compact) 8 else 20
        secondFigures = figures(tall = 64).also { seconds.addView(it, share(1f, top = inset)) }
        seconds.addView(caption("Sec"), LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(inset) })
        middle.addView(seconds, across(0.6f, middle))

        val more = extendTile(session)
        middle.addView(more, across(0.4f, middle))
        body.addView(middle, share(0.28f))

        val lower = row()
        val left = column()
        val ends = row().apply {
            gravity = Gravity.CENTER
            background = style.card(colors.surface)
            if (session.paused) {
                addView(caption("Paused"))
            } else {
                addView(caption("Ends"))
                addView(text(DateFormat.getTimeFormat(activity).format(Date(session.endAt)), Type.BODY, strong = true)
                    .apply { setPadding(activity.dp(10), 0, 0, 0) })
            }
        }
        left.addView(ends, share(1f, top = 0))
        val parachutes = row().apply {
            gravity = Gravity.CENTER
            background = style.card(colors.surface)
            addView(IconView(activity, Icon.PARACHUTE, colors.text), activity.dp(26), activity.dp(26))
            val value = if (prefs.exitRule == ExitRule.FREE) "Free exit" else "${prefs.parachutes().count}"
            addView(text(value, Type.BODY, strong = true).apply { setPadding(activity.dp(10), 0, 0, 0) })
        }
        left.addView(parachutes, share(1f))
        left.addView(soundTile(), share(1f))
        lower.addView(left, across(0.5f, lower))

        val open = appsTile()
        lower.addView(open, across(0.5f, lower))
        body.addView(lower, share(0.38f))

        // Say plainly whether the phone is locked or only this launcher.
        val shut = Blocks.lockReady(activity)
        // On a short screen the timer's buttons sit beside the slide, so that they cost no height.
        if (!compact) body.addView(timerButtons(session), fixed(60))
        // A short screen has no room to repeat what the end time's tile says.
        if (session.pomodoro || (session.paused && !compact)) {
            periodLabel = caption(periodName(session, System.currentTimeMillis())).also {
                body.addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP * 2) })
            }
        }
        val promise = if (shut) "Phone locked. Only allowed apps open."
        else "Phone lock is off: only Still is locked."
        body.addView(text(promise, Type.LABEL, colors.muted),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP * 2) })
        val slide = SlideControl(activity, style, "Slide to exit", Icon.PARACHUTE) { activity.requestLeave() }
        if (compact) {
            val bottom = row()
            bottom.addView(slide, across(1f, bottom))
            bottom.addView(timerButtons(session), LinearLayout.LayoutParams(activity.dp(if (session.paused) 120 else 64), MATCH)
                .apply { marginStart = activity.dp(GAP) })
            body.addView(bottom, fixed(54))
        } else {
            body.addView(slide, fixed(72))
        }
        body.addView(dock(locked = true), fixed(if (compact) 48 else 56, top = GAP * 2))
        return frame
    }

    /** A block on a cover screen: the countdown, more time, your apps and the way out. */
    private fun coverScreen(session: FocusSession): View {
        val frame = frame()
        val hero = tile(colors.surface)
        val hours = figures()
        timeFigures = hours
        hero.addView(hours, share(1f, top = 8).apply {
            marginStart = activity.dp(20)
            marginEnd = activity.dp(20)
        })
        addPeriodName(hero, session)
        hero.addView(statusLine(), LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(10) })
        frame.addView(hero, share(1f, top = 0))
        val row = row()
        val more = !session.pomodoro && prefs.extensions < MAX_EXTENSIONS
        row.addView(tile(colors.surface, if (more) ({ activity.extend(EXTEND_MINUTES) }) else null).apply {
            addView(text("+$EXTEND_MINUTES min", Type.APP, if (more) colors.text else colors.muted, strong = true))
        }, across(1f, row))
        val paused = session.paused
        row.addView(tile(colors.surface) {
            activity.changeBlock { if (paused) resume() else pause() }
        }.apply {
            contentDescription = if (paused) "Resume" else "Pause"
            addView(IconView(activity, if (paused) Icon.PLAY else Icon.PAUSE, colors.text, 22),
                activity.dp(28), activity.dp(28))
        }, across(0.6f, row))
        row.addView(tile(colors.text) { activity.openAllowed() }.apply {
            addView(text("Apps", Type.APP, colors.surface, strong = true))
        }, across(1f, row))
        frame.addView(row, fixed(60))
        frame.addView(SlideControl(activity, style, "Slide to exit", Icon.PARACHUTE) { activity.requestLeave() },
            fixed(54))
        return frame
    }

    /** "Paused" or the round of a Pomodoro, under the countdown. */
    private fun addPeriodName(hero: LinearLayout, session: FocusSession) {
        if (!session.pomodoro && !session.paused) return
        periodLabel = caption(periodName(session, System.currentTimeMillis())).also {
            hero.addView(it, LinearLayout.LayoutParams(WRAP, WRAP))
        }
    }

    /**
     * A block on a half folded phone, the two parts on either side of the hinge: the countdown
     * on the top or left, everything you touch on the bottom or right.
     */
    private fun halfScreen(session: FocusSession): View {
        val book = !tabletop
        val frame = frame()
        if (book) frame.orientation = LinearLayout.HORIZONTAL
        val (upper, lower) = halves(above = EDGE_DP, below = EDGE_DP)
        fun half(weight: Float) =
            if (book) across(1f, frame) else share(weight, top = if (frame.childCount == 0) 0 else GAP)
        val hero = tile(colors.surface)
        val hours = figures()
        timeFigures = hours
        hero.addView(hours, share(1f, top = 8).apply {
            marginStart = activity.dp(20)
            marginEnd = activity.dp(20)
        })
        addPeriodName(hero, session)
        hero.addView(statusLine(), LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(14) })
        frame.addView(hero, half(upper))

        val flat = column()
        val row = row()
        val seconds = tile(colors.surface)
        secondFigures = figures(tall = 64).also { seconds.addView(it, share(1f, top = 8)) }
        seconds.addView(caption("Sec"), LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = activity.dp(8) })
        row.addView(seconds, across(1f, row))
        row.addView(extendTile(session), across(1f, row))
        row.addView(appsTile(), across(1f, row))
        flat.addView(row, share(1f, top = 0))
        flat.addView(timerButtons(session), fixed(if (compact) 48 else 56))
        flat.addView(SlideControl(activity, style, "Slide to exit", Icon.PARACHUTE) { activity.requestLeave() },
            fixed(if (compact) 54 else 68))
        flat.addView(dock(locked = true), fixed(if (compact) 48 else 56))
        frame.addView(flat, half(lower))
        return frame
    }

    /**
     * The timer's buttons: pause while it runs; resume and start again once paused; skip during
     * a break. [end] adds a way out where there is no slide for it.
     */
    private fun timerButtons(session: FocusSession, end: Boolean = false): LinearLayout {
        val line = row()
        val resting = session.isBreak(System.currentTimeMillis())
        fun add(icon: Icon, label: String, filled: Boolean = false, action: () -> Unit) {
            val fill = if (filled) colors.text else colors.surface
            val button = tile(fill, action).apply {
                contentDescription = label
                addView(IconView(activity, icon, if (filled) colors.surface else colors.text, 22),
                    activity.dp(28), activity.dp(28))
            }
            line.addView(button, across(1f, line))
        }
        if (resting) add(Icon.SKIP, "Skip the break") { activity.changeBlock { skipBreak() } }
        if (session.paused) {
            add(Icon.PLAY, "Resume", filled = true) { activity.changeBlock { resume() } }
            add(Icon.RESTART, "Start this round again") { activity.changeBlock { restartPeriod() } }
        } else {
            add(Icon.PAUSE, "Pause") { activity.changeBlock { pause() } }
        }
        if (end) add(Icon.CLOSE, "End the block") { activity.requestLeave() }
        return line
    }

    /** "Paused", "Break" or "Focus", with the round of a Pomodoro. */
    private fun periodName(session: FocusSession, now: Long): String {
        val name = when {
            session.paused -> "Paused"
            session.isBreak(now) -> "Break"
            else -> "Focus"
        }
        return if (session.pomodoro) "$name  ·  ${session.round(now)} of ${session.rounds}" else name
    }

    private fun extendTile(session: FocusSession): LinearLayout {
        val used = prefs.extensions
        val more = if (!session.pomodoro && used < MAX_EXTENSIONS) {
            tile(colors.surface) { activity.extend(EXTEND_MINUTES) }
        } else {
            tile(colors.surface)
        }
        more.addView(text("+$EXTEND_MINUTES", Type.TITLE, strong = true))
        more.addView(caption("Min"), LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = activity.dp(4) })
        more.addView(row().apply {
            for (i in 0 until MAX_EXTENSIONS) {
                addView(View(activity).apply { setBackgroundColor(if (i < used) colors.accent else colors.raised) },
                    LinearLayout.LayoutParams(activity.dp(10), activity.dp(10)).apply { marginStart = activity.dp(5) })
            }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = activity.dp(if (compact) 6 else 14) })
        more.contentDescription = "Add $EXTEND_MINUTES minutes, $used of $MAX_EXTENSIONS used"
        return more
    }

    /** The way to everything that stays open: this tile, or a swipe left. */
    private fun appsTile() = tile(colors.text) { activity.openAllowed() }.apply {
        contentDescription = "Your apps"
        addView(IconView(activity, Icon.BAG, colors.accent, 30), activity.dp(40), activity.dp(40))
        addView(text("Apps", if (compact) Type.APP else Type.TITLE, colors.surface, strong = true))
        if (!wide) {
            addView(text("or swipe left", Type.LABEL, colors.surface).apply {
                alpha = 0.7f
                setPadding(0, activity.dp(4), 0, 0)
            })
        }
    }

    private fun soundTile() = tile(colors.surface) { activity.chooseSound() }.apply {
        val off = prefs.sound == Sound.OFF
        addView(caption(if (off) "Sound off" else prefs.sound.name, if (off) colors.muted else colors.accent))
    }

    // --- Desk ---

    /** Read from further away than a phone in the hand. */
    private fun enlarge(view: View) {
        if (view is TextView) view.textSize = DESK_TEXT
        if (view is ViewGroup) for (i in 0 until view.childCount) enlarge(view.getChildAt(i))
    }

    /**
     * Sideways during a block: the countdown takes the room and the rest keeps to the
     * edges, so that it can be read from a stand across a desk.
     */
    private fun deskScreen(session: FocusSession, now: Long): View {
        val resting = session.isOpen(now)
        val frame = row().apply {
            setPadding(style.edge, activity.dp(GAP * 2), style.edge, activity.dp(GAP * 2))
        }
        deskView = frame

        val main = column()
        val hero = tile(colors.surface)
        val figures = figures(if (resting) colors.accent else colors.text, tall = 240)
        timeFigures = figures
        hero.addView(figures, share(1f, top = 8).apply {
            marginStart = activity.dp(28)
            marginEnd = activity.dp(28)
        })
        progress = Figures(activity, style, prefs.clockStyle, colors.text).also {
            it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            hero.addView(it, MATCH, activity.dp(12))
        }
        val facts = row().apply { gravity = Gravity.CENTER }
        val ends = DateFormat.getTimeFormat(activity).format(Date(session.endAt))
        // A Pomodoro's end is the last round's, not that of the period being counted down.
        val label = when {
            session.paused -> periodName(session, now)
            resting -> "Break  ·  Pomodoro ends $ends"
            session.pomodoro -> "Focus  ·  Pomodoro ends $ends"
            else -> "Ends $ends"
        }
        facts.addView(caption(label, colors.text))
        facts.addView(caption("  ·  "))
        facts.addView(statusLine())
        enlarge(facts)
        hero.addView(facts, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            topMargin = activity.dp(8)
            bottomMargin = activity.dp(14)
        })
        main.addView(hero, share(1f, top = 0))

        val bottom = row()
        if (resting) {
            bottom.addView(timerButtons(session, end = true), across(1f, bottom))
        } else {
            bottom.addView(SlideControl(activity, style, "Slide to exit", Icon.PARACHUTE) { activity.requestLeave() },
                across(1f, bottom))
            bottom.addView(timerButtons(session), LinearLayout.LayoutParams(activity.dp(if (session.paused) 140 else 72), MATCH)
                .apply { marginStart = activity.dp(GAP) })
        }
        bottom.addView(soundTile(), LinearLayout.LayoutParams(activity.dp(120), MATCH).apply {
            marginStart = activity.dp(GAP)
        })
        main.addView(bottom, fixed(56))
        frame.addView(main, across(1f, frame))

        val side = column()
        if (!resting) {
            val seconds = tile(colors.surface)
            secondFigures = figures(tall = 48).also { seconds.addView(it, share(1f, top = 6)) }
            seconds.addView(caption("Sec"), LinearLayout.LayoutParams(WRAP, WRAP).apply {
                bottomMargin = activity.dp(8)
            })
            side.addView(seconds, share(1f, top = 0))
            side.addView(extendTile(session), share(1f))
        }
        side.addView(appsTile(), share(1.2f, top = gap(side)))
        frame.addView(side, LinearLayout.LayoutParams(activity.dp(132), MATCH).apply {
            marginStart = activity.dp(GAP)
        })
        return frame
    }

    /** Called once a second while a session is on screen. */
    fun update(session: FocusSession, now: Long) {
        val period = (session.periodRemaining(now) + 999) / 1000
        val hours = timeFigures ?: return
        if (secondFigures != null) {
            hours.text = time((period / 60).toInt())
            secondFigures?.text = String.format(Locale.ROOT, "%02d", period % 60)
        } else {
            // A break counts minutes and seconds in one.
            hours.text = time(period.toInt())
        }
        periodLabel?.let {
            val name = periodName(session, now)
            if (it.text.toString() != name.uppercase()) it.text = name.uppercase()
        }
        progress?.line(PROGRESS, 0 until (session.progress(now) * PROGRESS).toInt())
        deskView?.let {
            // Figures that stand still for hours can mark an OLED screen: move them a little.
            val (x, y) = DRIFT[((now / FocusSession.MINUTE) % DRIFT.size).toInt()]
            it.translationX = activity.dp(x).toFloat()
            it.translationY = activity.dp(y).toFloat()
        }
    }

    /** Touch and hold on empty space opens the menu; a double tap does the chosen action. */
    @SuppressLint("ClickableViewAccessibility")
    private fun holdForMenu(target: View) {
        val detector = GestureDetector(activity, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onLongPress(e: MotionEvent) {
                target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                activity.showHomeMenu()
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                activity.onDoubleTap()
                return true
            }
        })
        target.setOnTouchListener { _, event -> detector.onTouchEvent(event) }
    }

    fun setBattery(level: Int) {
        percent = level
        showBattery()
    }

    private fun showBattery() {
        val view = battery ?: return
        val lead = if (prefs.showDate || clockHere()) "  ·  " else ""
        val value = if (percent >= 0) "$lead$percent%" else ""
        if (view.text.toString() != value) view.text = value
    }

    companion object {
        const val GAP = 6
        private const val WIDE_DP = 600
        private const val COVER_DP = 480
        private const val RAIL_DP = 68
        /** The frame's padding, the top bar and the space under it. */
        private const val TOP_DP = 54
        /** The notice on Home and the space under it. */
        private const val NOTICE_DP = 42
        /** The frame's padding above and below. */
        private const val EDGE_DP = 8
        private const val EXTEND_MINUTES = 15
        private const val MAX_EXTENSIONS = 4
        private const val PROGRESS = 24
        private const val DESK_TEXT = 15f
        private val DRIFT = listOf(0 to 0, 3 to 2, 0 to 3, -3 to 2, -3 to -2, 0 to -3, 3 to -2)
    }
}
