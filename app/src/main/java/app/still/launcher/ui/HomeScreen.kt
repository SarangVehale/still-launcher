package app.still.launcher.ui

import android.annotation.SuppressLint
import android.graphics.Rect
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.TypedValue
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
import app.still.launcher.R
import app.still.launcher.block.Blocks
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.ExitRule
import app.still.launcher.core.FocusSession
import app.still.launcher.core.History
import app.still.launcher.core.ScreenShape
import app.still.launcher.core.Sound
import app.still.launcher.data.Prefs
import app.still.launcher.plural
import app.still.launcher.str
import app.still.launcher.tracking
import java.time.LocalDate
import java.time.LocalTime
import java.util.Date
import java.util.Locale

enum class Tab(private val titleRes: Int, val icon: Icon) {
    HOME(R.string.home, Icon.HOME),
    SESSION(R.string.focus, Icon.TIMER),
    ALLOWED(R.string.allowed, Icon.BAG),
    ROUTINES(R.string.routines, Icon.ROUTINE),
    STATS(R.string.stats, Icon.STATS),
    ;

    val title get() = str(titleRes)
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
    private var timeText: TextView? = null

    /** The timer's figures are on the screen. */
    val showsTimer get() = timeText != null
    private var periodLabel: TextView? = null
    private var dots: Dots? = null
    private var bunny: Bunny? = null

    /** A touch anywhere sets the bunny moving for a while. */
    fun wakeBunny() {
        bunny?.wake()
    }

    /** The sideways desk view is on show: the system bars are put away for it. */
    var desk = false
        private set
    private var deskView: View? = null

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
        timeText = null
        periodLabel = null
        dots = null
        bunny = null
        deskView = null
        val now = System.currentTimeMillis()
        val session = prefs.session(now)
        // Sideways, a block is a desk clock. A break is one too on a charger; otherwise
        // it gives the tabs back.
        desk = sideways && session != null && (!session.isOpen(now) || activity.plugged)
        val content = when {
            session != null && desk -> deskScreen(session)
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
        style.capped(this, Type.LABEL)
        gravity = Gravity.CENTER
    }

    fun figures(color: Int = colors.text, tall: Int = 112) =
        Figures(activity, style, prefs.clockStyle, color, tall)

    fun <T> segmented(items: List<T>, current: T, title: (T) -> String, hold: ((T) -> Unit)? = null, pick: (T) -> Unit): View = row().apply {
        background = style.card(colors.surface, activity.dp(24).toFloat())
        val inset = activity.dp(4)
        // The whole height takes the touch; only the highlight is drawn inset.
        setPadding(inset, 0, inset, 0)
        for (item in items) {
            val selected = item == current
            addView(text(title(item), Type.BODY, if (selected) colors.surface else colors.muted, true).apply {
                activity.style.capped(this, Type.BODY)
                maxLines = 1
                if (selected) background = InsetDrawable(style.card(colors.text, activity.dp(20).toFloat()), 0, inset, 0, inset)
                isSelected = selected
                isFocusable = true
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    pick(item)
                }
                if (hold != null) setOnLongClickListener { hold(item); true }
            }, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
    }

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
        frame.addView(topBar(), fixed(TOUCH, top = 0))
        if (tab == Tab.HOME) notice()?.let { frame.addView(it, fixed(48, top = 0)) }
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
            contentDescription = plural(R.plurals.tower_streak, streak, streak)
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
                    minimumWidth = activity.dp(TOUCH)
                }, WRAP, MATCH)
            }
            part(Icon.PARACHUTE, "$count", plural(R.plurals.parachutes_count, count, count)) { activity.explainParachutes() }
            part(Icon.SETTINGS, "", str(R.string.settings)) { activity.openSettings() }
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
                    style.capped(this, Type.LABEL)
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
            prefs.session()?.paused == true -> str(R.string.block_paused_tap_to_resume).let {
                if (prefs.session()?.waiting(System.currentTimeMillis()) == true) str(R.string.waiting_tap_to_start) else it
            } to { show(Tab.SESSION) }
            !activity.isDefaultHome -> str(R.string.set_still_as_your_home_app) to activity::requestDefault
            !Blocks.usageAllowed(activity) -> str(R.string.phone_lock_allow_usage_access) to activity::openLockSettings
            else -> return null
        }
        // The pill stays 36 dp tall; the touch target around it is the full 48.
        val pill = text(style.withPoint(words), Type.LABEL).apply {
            background = style.pressable(colors.surface, activity.dp(18).toFloat())
            isDuplicateParentStateEnabled = true
        }
        return FrameLayout(activity).apply {
            isFocusable = true
            contentDescription = words
            setOnClickListener { action() }
            addView(pill, FrameLayout.LayoutParams(MATCH, activity.dp(36), Gravity.CENTER))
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
        // Plain digits whatever the language: the figures are drawn from them, and have no others.
        val now = java.time.LocalTime.now()
        clock?.text = if (DateFormat.is24HourFormat(activity)) {
            String.format(Locale.ROOT, "%02d:%02d", now.hour, now.minute)
        } else {
            String.format(Locale.ROOT, "%d:%02d", (now.hour + 11) % 12 + 1, now.minute)
        }
    }

    // --- Status line ---

    /** The status bar is away at the desk, so the time has to be said here. */
    private fun clockHere() = desk

    private fun statusLine(home: Boolean = false): View {
        val line = row().apply { gravity = Gravity.CENTER }
        if (prefs.completedNotice) {
            line.addView(caption(str(R.string.block_complete)).apply { text = style.withPoint(str(R.string.block_complete_2)) })
            return line
        }
        fun add(view: TextView) {
            view.typeface = style.strong
            view.letterSpacing = tracking(0.12f)
            view.isAllCaps = true
            line.addView(view)
        }
        // With the date off the status bar still tells the time, where there is one.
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
            activity.nextAlarm()?.let { add(style.text("  ·  " + str(R.string.alarm_at, it), Type.LABEL, colors.muted)) }
        }
        return line
    }

    // --- Timer ---

    /**
     * What a Pomodoro shows: its name, the time in large thin figures, a dot for each round and,
     * where there is room for it, the bunny, under them or, sideways, beside them. Before a
     * start, [session] is null.
     */
    private fun face(session: FocusSession?, figure: Float, drawing: Boolean): LinearLayout = column().apply {
        gravity = Gravity.CENTER
        val beside = drawing && sideways
        val figures = if (beside) column().apply { gravity = Gravity.CENTER } else this
        periodLabel = text("", Type.BODY, colors.muted).also {
            figures.addView(it, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        timeText = TextView(activity).apply {
            gravity = Gravity.CENTER
            typeface = style.thin
            setTextColor(if (session != null && session.isBreak(System.currentTimeMillis())) colors.accent else colors.text)
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(24, figure.toInt(), 2, TypedValue.COMPLEX_UNIT_DIP)
        }.also {
            // With the bunny under it the figures take a share of the height; alone, they are
            // only as tall as they need, so that the dots stay close.
            val tall = activity.resources.configuration.screenHeightDp * if (desk) 0.6f else 0.28f
            val params = if (drawing && !beside) {
                LinearLayout.LayoutParams(MATCH, 0, 1.3f)
            } else {
                LinearLayout.LayoutParams(MATCH, activity.dp(minOf(figure * 1.05f, tall).toInt()))
            }
            figures.addView(it, params)
        }
        dots = Dots(activity, colors).also { figures.addView(it, LinearLayout.LayoutParams(MATCH, activity.dp(24))) }
        if (beside) {
            orientation = LinearLayout.HORIZONTAL
            addView(figures, LinearLayout.LayoutParams(0, MATCH, 1.6f))
        }
        if (drawing) {
            bunny = Bunny(activity, colors).also {
                addView(it, if (beside) LinearLayout.LayoutParams(0, MATCH, 1f) else share(1.7f))
            }
        }
    }

    /** Before a start: the Pomodoro, which a tap changes, and the slide that begins it. */
    private fun idleTimer(content: LinearLayout) {
        val face = face(null, figure = 132f, drawing = (sideways || !compact) && !cover && !tabletop).apply {
            isFocusable = true
            contentDescription = str(R.string.pomodoro_desc, prefs.pomodoroWork, prefs.pomodoroRounds)
            setOnClickListener { activity.choosePomodoro() }
        }
        val slide = SlideControl(activity, style, str(R.string.slide_to_start), Icon.PLAY) { activity.startSession() }
        if (tabletop && !wide) {
            val (upper, lower) = halves(above = TOP_DP, below = if (compact) 58 else 68)
            content.addView(face, share(upper, top = 0))
            val rest = column().apply { gravity = Gravity.BOTTOM }
            rest.addView(slide, fixed(if (compact) 54 else 68))
            content.addView(rest, share(lower))
        } else {
            content.addView(face, share(1f, top = 0))
            content.addView(slide, fixed(if (compact) 54 else 68))
        }
        showIdle()
    }

    private fun showIdle() {
        periodLabel?.text = style.withPoint(str(R.string.status_pomodoro))
        timeText?.text = String.format(Locale.ROOT, "%02d:00", prefs.pomodoroWork)
        dots?.show(prefs.pomodoroRounds, 0)
        bunny?.show(Bunny.Mood.IDLE, 0)
    }

    private fun sessionTab(content: LinearLayout, session: FocusSession?, now: Long) {
        if (session == null) return idleTimer(content)
        // A break, or a pause that opens the phone.
        content.addView(face(session, figure = 132f, drawing = (sideways || !compact) && !cover), share(1f, top = 0))
        content.addView(controls(session), fixed(72))
    }

    /**
     * The timer's buttons: pause while it runs; once paused, skip, play, start again and end.
     * Only the cross, which ends the whole block, costs a parachute.
     */
    private fun controls(session: FocusSession): View {
        val line = row().apply { gravity = Gravity.CENTER }
        fun add(icon: Icon, label: String, action: () -> Unit) {
            val button = FrameLayout(activity).apply {
                background = style.pressable(colors.background)
                isFocusable = true
                contentDescription = label
                addView(IconView(activity, icon, colors.text, 28),
                    FrameLayout.LayoutParams(activity.dp(28), activity.dp(28), Gravity.CENTER))
                setOnClickListener {
                    Haptics.click(it)
                    action()
                }
            }
            line.addView(button, LinearLayout.LayoutParams(activity.dp(68), MATCH))
        }
        if (!session.paused) {
            add(Icon.PAUSE, str(R.string.pause)) { activity.changeBlock { pause() } }
            return line
        }
        val resting = session.isBreak(System.currentTimeMillis())
        // Skipping the last focus time would end the block; the cross does that, and costs a parachute.
        if (session.canSkip(System.currentTimeMillis())) {
            add(Icon.SKIP, if (resting) str(R.string.skip_the_break) else str(R.string.skip_to_the_break)) { activity.changeBlock { skip() } }
        }
        val waiting = session.waiting(System.currentTimeMillis())
        add(Icon.PLAY, if (waiting) str(R.string.start) else str(R.string.resume)) { activity.changeBlock { resume() } }
        // A routine ends at its set time; starting it again would push that back.
        if (session.pomodoro && !waiting) {
            add(Icon.RESTART, str(R.string.start_this_round_again)) { activity.changeBlock { restartPeriod() } }
        }
        add(Icon.CLOSE, str(R.string.end_the_block_2)) { activity.requestLeave() }
        return line
    }

    // --- Dock ---

    /**
     * Search and a row of icons, with the phone apart. On home the icons are your dock apps;
     * during a block only the ones always allowed.
     */
    private fun dock(locked: Boolean, home: Boolean = false): View {
        val apps = activity.apps.apps
        val always = activity.apps.always
        val phone = always.firstOrNull()
        val chosen = if (home) AppKey.resolveAll(prefs.favorites, apps) else always.drop(1)
        val shown = chosen.distinct().filter { it.key != phone?.key }
        val side = activity.dp(if (compact) 30 else 34)
        val cell = activity.dp(if (compact) 40 else 48)

        val icons = row().apply { gravity = Gravity.CENTER_VERTICAL }
        icons.addView(IconView(activity, Icon.SEARCH, colors.text, 20).apply {
            isFocusable = true
            contentDescription = if (locked) str(R.string.search_allowed_apps) else str(R.string.search_apps)
            setOnClickListener { activity.openSearch() }
        }, cell, MATCH)
        for (app in shown) icons.addView(appIcon(app, side), cell, MATCH)
        if (locked) musicButton(side)?.let { icons.addView(it, cell, MATCH) }
        if (home && shown.size < Prefs.DOCK && activity.apps.loaded) {
            icons.addView(text("+", Type.APP, colors.muted).apply {
                isFocusable = true
                contentDescription = str(R.string.add_an_app_to_the_dock)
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

    /** The music app that stays open during a block, or a short list when there are several. */
    private fun musicButton(side: Int): View? {
        if (!prefs.music) return null
        val players = activity.apps.music.distinctBy { it.packageName }
        val first = players.firstOrNull() ?: return null
        if (players.size == 1) return appIcon(first, side)
        return appIcon(first, side).apply {
            contentDescription = str(R.string.music_apps)
            setOnClickListener {
                Haptics.tap(it)
                activity.sheet.show(str(R.string.music), players.map { app -> Sheet.Option(app.label) { activity.launch(app) } })
            }
            setOnLongClickListener(null)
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

    /**
     * A block: the timer, its button and the essentials. Your other allowed apps are behind a
     * swipe left or search. Half folded, the timer and the buttons sit either side of the hinge.
     */
    private fun locked(session: FocusSession): View {
        val frame = frame()
        val half = activity.posture != ScreenShape.Posture.FLAT && !cover
        val book = half && !tabletop
        if (book) frame.orientation = LinearLayout.HORIZONTAL
        val face = face(session, figure = 150f, drawing = !compact && !cover && !half)
        val below = column().apply { gravity = Gravity.BOTTOM }
        val parachutes = parachuteChip()
        below.addView(controls(session), fixed(if (compact) 56 else 80))
        // Say so when only this launcher is locked, and not the phone.
        if (!Blocks.lockReady(activity)) {
            below.addView(text(str(R.string.phone_lock_is_off_only_still), Type.LABEL, colors.muted),
                LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = activity.dp(GAP) })
        }
        below.addView(dock(locked = true), fixed(if (compact) 48 else 56, top = GAP * 2))
        when {
            book -> {
                frame.addView(face, across(1f, frame))
                frame.addView(below, across(1f, frame))
            }
            half -> {
                val (upper, lower) = halves(above = EDGE_DP, below = EDGE_DP)
                frame.addView(face, share(upper, top = 0))
                frame.addView(below, share(lower))
            }
            else -> {
                parachutes?.let { frame.addView(it, fixed(TOUCH, top = 0)) }
                frame.addView(face, share(1f, top = 0))
                frame.addView(below, LinearLayout.LayoutParams(MATCH, WRAP))
            }
        }
        if (parachutes != null && (book || half)) below.addView(parachutes, 0, fixed(TOUCH, top = 0))
        return frame
    }

    /** What is left to end a block with, small in the corner; null when leaving costs nothing. */
    private fun parachuteChip(): View? {
        if (prefs.exitRule != ExitRule.PARACHUTE) return null
        val count = prefs.parachutes().count
        return row().apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            addView(row().apply {
                gravity = Gravity.CENTER
                background = style.card(colors.surface, activity.dp(18).toFloat())
                setPadding(activity.dp(10), 0, activity.dp(14), 0)
                isFocusable = true
                contentDescription = plural(R.plurals.parachutes_count, count, count)
                setOnClickListener { activity.explainParachutes() }
                addView(IconView(activity, Icon.PARACHUTE, colors.text, 16), activity.dp(24), MATCH)
                addView(text("$count", Type.LABEL, strong = true))
            }, WRAP, MATCH)
        }
    }

    // --- Desk ---

    /** Read from further away than a phone in the hand. */
    private fun enlarge(view: View) {
        if (view is TextView) view.textSize = DESK_TEXT
        if (view is ViewGroup) for (i in 0 until view.childCount) enlarge(view.getChildAt(i))
    }

    /**
     * Sideways during a block: the countdown takes the screen, so that it can be read from a
     * stand across a desk.
     */
    private fun deskScreen(session: FocusSession): View {
        val frame = column().apply {
            setPadding(style.edge, activity.dp(GAP * 2), style.edge, activity.dp(GAP * 2))
        }
        deskView = frame
        frame.addView(face(session, figure = 260f, drawing = false), share(1f, top = 0))
        val bottom = row().apply { gravity = Gravity.CENTER }
        val facts = statusLine()
        enlarge(facts)
        bottom.addView(facts, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = activity.dp(16) })
        bottom.addView(controls(session), LinearLayout.LayoutParams(WRAP, MATCH))
        frame.addView(bottom, fixed(56))
        return frame
    }

    /** Called once a second while a session is on screen. */
    fun update(session: FocusSession, now: Long) {
        val view = timeText ?: return
        val left = (session.periodRemaining(now) + 999) / 1000
        val value = if (left >= 3600) {
            String.format(Locale.ROOT, "%d:%02d:%02d", left / 3600, left / 60 % 60, left % 60)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", left / 60, left % 60)
        }
        if (view.text.toString() != value) view.text = value
        val resting = session.isBreak(now)
        val waiting = session.waiting(now)
        val name = when {
            session.paused && !waiting -> str(R.string.status_paused)
            resting -> if (session.isLong(now)) str(R.string.long_break_2) else str(R.string.status_break)
            session.pomodoro -> str(R.string.status_focus)
            // A routine counts down to its end in one stretch.
            else -> str(R.string.status_block)
        }
        val label = style.withPoint(name)
        if (periodLabel?.text?.toString() != label.toString()) periodLabel?.text = label
        val done = if (session.pomodoro) session.round(now) - (if (resting) 0 else 1) else 0
        dots?.show(session.rounds, done)
        val mood = when {
            session.paused && !waiting -> Bunny.Mood.IDLE
            resting -> Bunny.Mood.BREAK
            else -> Bunny.Mood.FOCUS
        }
        bunny?.show(mood, if (session.pomodoro) session.round(now) else 1)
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
        private const val DESK_TEXT = 15f
        private val DRIFT = listOf(0 to 0, 3 to 2, 0 to 3, -3 to 2, -3 to -2, 0 to -3, 3 to -2)
    }
}
