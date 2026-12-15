package app.still.launcher.ui

import app.still.launcher.block.Blocks
import android.view.WindowManager
import android.content.pm.ActivityInfo
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.SearchManager
import android.Manifest
import android.content.ContentUris
import android.net.Uri
import android.provider.CalendarContract
import android.content.ClipData
import android.content.ClipboardManager
import android.provider.AlarmClock
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import java.util.Date
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import app.still.launcher.core.ScreenShape
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.ExitRule
import app.still.launcher.core.FocusSession
import app.still.launcher.core.Friction
import app.still.launcher.core.GestureAction
import app.still.launcher.core.Parachutes
import app.still.launcher.core.Sound
import app.still.launcher.core.Theme
import app.still.launcher.core.Visibility
import app.still.launcher.core.Event
import app.still.launcher.data.CalendarSource
import app.still.launcher.data.Prefs
import app.still.launcher.data.UsageToday
import java.time.LocalTime

/** The HOME activity. Search and the tower are layers inside it, not separate screens. */
class HomeActivity : BaseActivity() {
    private lateinit var screen: HomeScreen
    lateinit var widgets: Widgets
        private set
    lateinit var calendar: CalendarSource
        private set
    private var search: SearchView? = null
    private var tower: View? = null
    private lateinit var rail: LetterRail

    private val handler = Handler(Looper.getMainLooper())
    private var resumed = false
    /** What the screen was last built for: no session, a running one or a rest. */
    private var state = ""
    var isDefaultHome = true
        private set
    private var batteryRegistered = false
    private var look = ""

    /** The settings that colours and fonts are built from: a change needs fresh views. */
    private fun currentLook() = "${prefs.look(systemDark)}/${prefs.accent}/${prefs.typeface}/${prefs.textSize}"

    private val onAppsChanged: () -> Unit = {
        render()
        search?.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = currentLook()
        widgets = Widgets(this)
        calendar = CalendarSource(this) { render() }
        if (!prefs.setupDone && !prefs.setupResume) {
            // Someone updating has already set Still up.
            if (DefaultHome.isDefault(this) || Blocks.usageAllowed(this)) {
                prefs.setupDone = true
            } else if (savedInstanceState == null) {
                openSetup()
            }
        }
        if (savedInstanceState == null) widgets.prune() else widgets.restore(savedInstanceState)
        screen = HomeScreen(this)
        root.addView(screen.view, MATCH, MATCH)
        rail = LetterRail(this, style) { letter -> search?.jumpTo(letter) }
        root.addView(rail, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.BOTTOM).apply {
            bottomMargin = dp(RAIL_BOTTOM_DP)
            topMargin = dp(RAIL_TOP_DP)
        })
        rail.visibility = View.GONE
        placeRail()
        savedInstanceState?.getString(STATE_TAB)?.let { name ->
            Tab.entries.firstOrNull { it.name == name }?.let(screen::show)
        }
    }

    /** Turning the phone keeps everything as it is and only lays it out again. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        sheet.dismiss()
        val towered = tower != null
        closeTower()
        placeRail()
        // The new size is known only after the next layout pass.
        root.post {
            render()
            if (towered) openTower()
        }
    }

    private fun placeRail() {
        val sideways = resources.configuration.sideways
        rail.layoutParams = (rail.layoutParams as FrameLayout.LayoutParams).apply {
            bottomMargin = dp(if (sideways) RAIL_BOTTOM_DP / 2 else RAIL_BOTTOM_DP)
            topMargin = dp(if (sideways) RAIL_TOP_DP / 4 else RAIL_TOP_DP)
        }
    }

    /** The app Still opened last, and when: the one thing that may come to the front without a catch. */
    private var openedPackage = ""
    private var openedAt = 0L

    /** An app reached from outside Still that has a wait, to be opened again the proper way. */
    private var caught: AppEntry? = null

    private val watch = Runnable { catchRecents() }

    /**
     * Soon after Still goes behind, looks at which app came to the front. If it has a wait and Still
     * did not open it, the person reached it from the recent apps: Still comes back and asks.
     */
    private fun catchRecents() {
        if (!prefs.recentsGate || isLocked() || !Blocks.usageAllowed(this) || resumed) return
        val now = System.currentTimeMillis()
        val events = getSystemService(android.app.usage.UsageStatsManager::class.java)
            .queryEvents(now - 6_000, now) ?: return
        val event = android.app.usage.UsageEvents.Event()
        var front = ""
        while (events.getNextEvent(event)) {
            @Suppress("DEPRECATION")
            if (event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) front = event.packageName
        }
        if (front.isEmpty() || front == packageName) return
        if (front == openedPackage && now - openedAt < 15_000) return
        val app = apps.apps.firstOrNull { it.packageName == front && prefs.hasFriction(it.key) } ?: return
        caught = app
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(watch)
        apps.addListener(onAppsChanged)
        widgets.start()
        calendar.start()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TAB, screen.tab.name)
        widgets.save(outState)
    }

    @Deprecated("The platform's own results API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        widgets.result(requestCode, resultCode, data)
    }

    // --- Calendar ---

    private fun openSetup() = startActivity(Intent(this, SetupActivity::class.java))

    fun allowCalendar() = Access.CALENDAR.request(this)

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == Access.CALENDAR_REQUEST) {
            calendar.start()
            render()
        }
    }

    fun openEvent(event: Event) = start(
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end),
    )

    fun newEvent() = start(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))

    /** Only web links: the text comes from calendar invites, which anyone can send. */
    fun openLink(link: String) {
        val uri = Uri.parse(link)
        if (uri.scheme.equals("https", ignoreCase = true)) start(Intent(Intent.ACTION_VIEW, uri))
    }

    private fun start(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure { toast("No app can open this") }
    }

    /** What stands in the middle of home: the calendar, or one widget from a work app. */
    fun editWidgets() {
        val choices = widgets.choices()
        val current = widgets.current()
        sheet.custom(
            "Calendar or widget",
            "One at a time. Only work apps are listed: mail, calendar, tasks, notes and work chat.",
        ) { column ->
            val calendar = style.column().also { style.tile(it, vertical = 8) }
            val built = "Still's calendar"
            val own = if (current == null) style.withPoint(built) else built
            calendar.addView(style.button(own, Type.APP, style.colors.text) {
                sheet.dismiss()
                widgets.remove()
            }.apply { isSelected = current == null }, MATCH, WRAP)
            column.addView(calendar, MATCH, WRAP)
            val groups = choices.map { app ->
                val group = style.column()
                group.addView(style.label(app.label).apply { setPadding(style.inner, dp(14), style.inner, dp(6)) })
                val tile = style.column().also { style.tile(it, vertical = 8) }
                for ((info, name) in app.widgets) {
                    val on = current?.info?.provider == info.provider && current.info.profile == info.profile
                    tile.addView(style.button(if (on) style.withPoint(name) else name, Type.APP, style.colors.text) {
                        sheet.dismiss()
                        if (!on) widgets.add(info)
                    }.apply { isSelected = on }, MATCH, WRAP)
                }
                group.addView(tile, MATCH, WRAP)
                group to (app.label + " " + app.widgets.joinToString(" ") { it.second })
            }
            if (groups.isEmpty()) {
                column.addView(style.text("No work app on this phone has a widget.", Type.BODY, style.colors.muted).apply {
                    setPadding(style.inner, dp(14), style.inner, 0)
                })
            } else {
                column.addView(sheet.searchField("Search widgets") { query ->
                    for ((group, words) in groups) group.isVisible(words.contains(query, ignoreCase = true))
                }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) })
            }
            for ((group, _) in groups) column.addView(group, MATCH, WRAP)
        }
    }

    override fun onResume() {
        super.onResume()
        if (look != currentLook()) {
            recreate()
            return
        }
        resumed = true
        hinge.start()
        still.blocks.homeInFront = true
        if (prefs.setupResume) {
            prefs.setupResume = false
            openSetup()
        }
        still.blocks.changed()
        isDefaultHome = DefaultHome.isDefault(this)
        // Android forgets after a few days, so the record is topped up without Stats being opened.
        if (prefs.screenTime) still.screenTime.refresh(age = SIX_HOURS)
        render()
        search?.refresh()
        tick.run()
        caught?.let { app ->
            caught = null
            launch(app)
        }
    }

    override fun onPause() {
        resumed = false
        hinge.stop()
        still.blocks.homeInFront = false
        handler.removeCallbacks(tick)
        syncBatteryReceiver(wanted = false)
        super.onPause()
    }

    override fun onStop() {
        // Come back to a clean home screen, and keep no search views while hidden.
        sheet.dismiss()
        closeSearch()
        closeTower()
        // "Block complete" has been on screen once; do not show it again.
        prefs.completedNotice = false
        handler.postDelayed(watch, 1_200)
        handler.postDelayed(watch, 2_800)
        apps.removeListener(onAppsChanged)
        widgets.stop()
        calendar.stop()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The home button or gesture while already here returns to the session tab.
        sheet.dismiss()
        closeSearch()
        closeTower()
        screen.show(Tab.HOME)
        if (intent.getBooleanExtra(EXTRA_WIDGETS, false)) editWidgets()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            if (screen.desk) fitSystemBars()
            search?.onWindowFocused()
        }
    }

    override fun onBack() {
        // Home never finishes.
        val open = search
        when {
            open != null -> if (!open.back()) closeSearch()
            tower != null -> closeTower()
            else -> screen.show(Tab.HOME)
        }
    }

    // --- Rendering ---

    private fun stateOf(now: Long): String {
        val session = prefs.session(now) ?: return "idle"
        val part = if (session.isBreak(now)) "break" else "work"
        return "$part ${session.isOpen(now)} ${session.paused}"
    }

    /** The round whose break has been put on screen; 0 when no break is running. */
    private var announced = 0

    fun render() {
        val now = System.currentTimeMillis()
        state = stateOf(now)
        // The charger is read first, because the layout depends on it.
        syncBatteryReceiver(wanted = resumed && (prefs.showBattery || prefs.session(now) != null))
        // A break that has just begun is shown on the timer, where it counts down, and not left
        // behind a home screen that looks as if nothing happened.
        val session = prefs.session(now)
        val round = if (session != null && session.isBreak(now) && !session.paused) session.round(now) else 0
        if (round == 0) announced = 0
        if (round != 0 && round != announced) {
            announced = round
            if (resumed && screen.tab != Tab.SESSION) return screen.show(Tab.SESSION)
        }
        screen.render()
    }

    private val hinge by lazy { Hinge(this) { render() } }

    /** How a folding phone is being held; always flat on other phones. */
    val posture: ScreenShape.Posture get() = hinge.posture

    /** The phone is on a charger. */
    var plugged = false
        private set

    /** Called after every layout: the desk view takes the whole screen. */
    fun fitSystemBars() {
        showBars(status = !screen.desk, navigation = !screen.desk)
        fitDesk()
    }

    /**
     * On a charger during a block the screen turns with the phone, even with rotation locked,
     * and stays on in the desk view only: a phone lying on a charger upright may go dark.
     */
    private fun fitDesk() {
        val on = plugged && prefs.deskCharging && prefs.session(System.currentTimeMillis()) != null
        if (on && screen.desk) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val turn = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (requestedOrientation != turn) requestedOrientation = turn
    }

    /**
     * Runs only while visible: every second during a session, and once a minute while the
     * clock is on screen or a routine is waiting to start.
     */
    private val tick = object : Runnable {
        override fun run() {
            handler.removeCallbacks(this)
            if (!resumed) return
            // The automatic theme turns over while home is open.
            if (look != currentLook()) return recreate()
            val now = System.currentTimeMillis()
            if (stateOf(now) != state) {
                sheet.dismiss()
                if (state == "idle") closeSearch()
                render()
                search?.refresh()
            }
            screen.updateClock()
            if (screen.tab == Tab.HOME && now >= screen.agendaExpires) screen.render()
            val session = prefs.session(now)
            if (session != null) {
                screen.update(session, now)
                // Wake on the next whole second of the session so the display never skips.
                // Nothing moves during a pause.
                handler.postDelayed(this, if (session.paused) 60_000 else (session.remaining(now) - 1) % 1000 + 1)
            } else if (screen.tab == Tab.HOME || prefs.anyRoutine || prefs.theme == Theme.AUTO) {
                handler.postDelayed(this, 60_000 - now % 60_000)
            }
        }
    }

    fun retick() {
        tick.run()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val was = plugged
            readBattery(intent)
            if (plugged != was) {
                fitDesk()
                render()
            }
        }
    }

    private fun readBattery(intent: Intent) {
        plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) screen.setBattery(level * 100 / scale)
    }

    /** Listens only while the battery figure or the charger matters. */
    private fun syncBatteryReceiver(wanted: Boolean) {
        if (wanted == batteryRegistered) return
        if (wanted) {
            // A sticky system broadcast: the current state is returned immediately.
            registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::readBattery)
        } else {
            unregisterReceiver(batteryReceiver)
        }
        batteryRegistered = wanted
    }

    // --- Layers ---

    /** The rail shows only beside All apps. */
    fun syncRail() {
        if (!::rail.isInitialized) return
        val letters = if (prefs.letterRail) search?.railLetters().orEmpty() else emptyList()
        rail.letters = letters
        rail.visibility = if (letters.isEmpty()) View.GONE else View.VISIBLE
    }

    fun openSearch(allApps: Boolean = false, hint: String? = null, pick: ((AppEntry) -> Unit)? = null) {
        if (search != null) return
        sheet.dismiss()
        val view = SearchView(this, allApps, pick, hint)
        search = view
        root.addView(view, root.indexOfChild(rail), FrameLayout.LayoutParams(MATCH, MATCH))
        syncRail()
        screen.view.visibility = View.INVISIBLE
        view.onOpened()
    }

    fun closeSearch() {
        val view = search ?: return
        search = null
        view.onClosing()
        screen.view.visibility = View.VISIBLE
        syncRail()
        root.removeView(view)
    }

    fun openTower() {
        if (tower != null) return
        val view = towerView(this, ::closeTower)
        tower = view
        root.addView(view, MATCH, MATCH)
        screen.view.visibility = View.INVISIBLE
    }

    private fun closeTower() {
        val view = tower ?: return
        tower = null
        root.removeView(view)
        screen.view.visibility = View.VISIBLE
    }

    // --- Apps ---

    /** Locked means this launcher shows only what is in the bag. */
    fun isLocked(now: Long = System.currentTimeMillis()) = prefs.session(now)?.isOpen(now) == false

    /** What was chosen to stay open, with music apps if wanted. */
    fun allowedApps(): List<AppEntry> = (
        AppKey.resolveAll(prefs.allowed, apps.apps) +
            (if (prefs.music) apps.music else emptyList()) +
            (if (prefs.banking) apps.banking else emptyList())
        ).distinct()

    fun allowedKeys(): List<String> = (apps.always + allowedApps()).map { it.key }

    /** Re-checked at launch so that no path (gesture, stale row, shortcut) can bypass a session. */
    private fun blocked(app: AppEntry): Boolean {
        val blocked = apps.loaded && Visibility.visible(apps.apps, isLocked(), allowedKeys())
            .none { it.key == app.key }
        if (blocked) toast("Not allowed during this block")
        return blocked
    }

    private fun remember(app: AppEntry) {
        // An app kept out of recent apps stays out of search's recently used ones too.
        if (prefs.recentsEnabled && !prefs.leftOutOfRecents(app.key)) {
            prefs.recents = (listOf(app.key) + prefs.recents.filterNot { it == app.key }).take(Prefs.MAX_RECENTS)
        }
    }

    /**
     * Runs [open] at once, or after the step an app that leads you astray gets: a wait that
     * grows with each open and with time over the daily limit, and a line on what for.
     * Only opens from Still pass through here; one from a link or a notification does not.
     */
    private fun afterPause(app: AppEntry, open: () -> Unit) {
        if (!prefs.hasFriction(app.key)) return open()
        val opens = prefs.opensToday(app.key)
        val limit = prefs.dailyLimit
        val used = if (limit > 0 && Blocks.usageAllowed(this)) UsageToday.minutes(this, AppKey.packageOf(app.key)) else null
        val over = used != null && used >= limit
        val lines = buildList {
            if (opens > 0) add("Opened $opens ${if (opens == 1) "time" else "times"} today.")
            if (used != null) add("$used of $limit min used today.")
            add(if (over) "You are over your limit. Is this worth it?" else "Is this what you picked up the phone for?")
        }
        sheet.gate(
            "Open ${app.label}?", lines.joinToString("\n"),
            Friction.delay(opens, prefs.risingPause, over), prefs.askWhy,
        ) { reason ->
            prefs.countOpen(app.key)
            if (reason.isNotEmpty()) prefs.addReason(app.key, reason)
            open()
        }
    }

    /**
     * The app's quick actions. None for an app kept out of recent apps: Android would list it
     * again, and going the long way round is the point.
     */
    fun shortcuts(app: AppEntry, limit: Int): List<ShortcutInfo> =
        if (apps.isPersonal(app) && prefs.leftOutOfRecents(app.key)) emptyList() else apps.shortcuts(app, limit)

    fun launchShortcut(app: AppEntry, shortcut: ShortcutInfo) {
        if (blocked(app)) return
        afterPause(app) {
            if (apps.startShortcut(shortcut, null)) remember(app) else toast("Could not open that shortcut")
        }
    }

    fun searchWeb(query: String) {
        if (query.isEmpty() || isLocked()) return
        val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
        runCatching { startActivity(intent) }.onFailure { toast("No app can search the web") }
    }

    fun launch(app: AppEntry, bounds: Rect? = null) {
        if (blocked(app)) return
        afterPause(app) {
            if (apps.launch(app, bounds)) {
                openedPackage = app.packageName
                openedAt = System.currentTimeMillis()
                remember(app)
            } else {
                toast("Could not open ${app.label}")
                apps.reload()
            }
        }
    }

    fun copy(value: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Result", value))
        // Android 13 and later says so itself.
        if (Build.VERSION.SDK_INT < 33) toast("Copied $value")
    }

    // --- Clock ---

    private fun openSystem(intent: Intent) {
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast("No app for that") }
    }

    fun openClock() = openSystem(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun openCalendar() =
        openSystem(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))

    /** The next alarm within a day, as a time, or null. */
    fun nextAlarm(): String? {
        val next = getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime ?: return null
        if (next - System.currentTimeMillis() > 24 * 60 * 60_000L) return null
        return android.text.format.DateFormat.getTimeFormat(this).format(Date(next))
    }

    fun bindIcon(view: ImageView, app: AppEntry, size: Int, plain: Int? = null) =
        still.icons.bind(view, app, size, apps, plain)

    private fun chosenKeys() = AppKey.resolveAll(prefs.allowed, apps.apps).map { it.key }

    fun allowedChanged() {
        still.blocks.changed()
        render()
    }

    /** Choose an app to stay open during blocks. */
    fun addAllowed() = openSearch(allApps = true, hint = "Allow during blocks") { app ->
        val keys = chosenKeys()
        when {
            app.key in keys -> toast("${app.label} is already allowed")
            apps.always.any { it.key == app.key } -> toast("${app.label} is always allowed")
            else -> {
                prefs.allowed = keys + app.key
                closeSearch()
                render()
            }
        }
    }

    /** Everything that opens during a block, as one list. */
    fun openAllowed() = openSearch(allApps = true)

    // --- Home apps ---

    /** The dock's apps. The phone has its own button beside them and takes none of their places. */
    private fun dockApps(): List<AppEntry> =
        AppKey.resolveAll(prefs.favorites, apps.apps).filter { it.key != apps.always.firstOrNull()?.key }

    private fun favoriteKeys() = dockApps().map { it.key }

    fun addFavorite() = openSearch(allApps = true, hint = "Add to the dock") { app ->
        val keys = favoriteKeys()
        if (app.key in keys) {
            toast("${app.label} is already in the dock")
        } else {
            prefs.favorites = (keys + app.key).take(Prefs.DOCK)
            closeSearch()
            render()
        }
    }

    private fun rename(app: AppEntry) = sheet.custom("Rename", "Leave empty to use the app's own name.") { column ->
        val field = EditText(this).apply {
            style.apply(this, Type.APP, style.colors.text)
            setText(app.label)
            isSingleLine = true
            background = style.card(style.colors.surface)
            setPadding(style.inner, dp(16), style.inner, dp(16))
            selectAll()
        }
        column.addView(field, MATCH, WRAP)
        column.addView(style.pill("Save", filled = true) {
            prefs.setName(app.key, field.text.toString())
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
            sheet.dismiss()
            apps.reload()
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        field.requestFocus()
        field.post { getSystemService(InputMethodManager::class.java).showSoftInput(field, 0) }
    }

    // --- Sessions ---

    fun startSession() {
        val now = System.currentTimeMillis()
        val session = FocusSession.pomodoro(now, prefs.pomodoroWork, prefs.pomodoroRest, prefs.pomodoroCycles)
        if (prefs.exitRule == ExitRule.PARACHUTE && prefs.parachutes().count == 0 &&
            session.remaining(now) > FocusSession.LONG_MINUTES * FocusSession.MINUTE
        ) {
            sheet.show(
                "Parachute needed",
                emptyList(),
                "A block over 3 hours needs a parachute on board. Add one in Settings, or choose a shorter block.",
            )
            render()
            return
        }
        prefs.begin(session)
        render()
        tick.run()
    }

    /** Pause, resume, skip a break or start the round again; then show where that leaves things. */
    fun changeBlock(change: Prefs.() -> Unit) {
        prefs.change()
        if (!isLocked()) screen.show(Tab.SESSION)
        render()
        search?.refresh()
        tick.run()
    }

    fun routinesChanged() {
        render()
        tick.run()
    }

    fun requestLeave() {
        val now = System.currentTimeMillis()
        val session = prefs.session(now) ?: return render()
        // Leaving during a rest costs nothing.
        val costs = prefs.exitRule == ExitRule.PARACHUTE && !session.isBreak(now)
        val left = prefs.parachutes().count
        if (costs && left == 0) {
            sheet.show(
                "No parachutes",
                emptyList(),
                "This block ends when its time is up. Calls and your allowed apps stay at hand.",
            )
            return
        }
        sheet.confirm(
            if (costs) "Use a parachute?" else "End the block?",
            if (costs) "You have $left. Only the time already done is counted."
            else "Only the time already done is counted.",
            yes = if (costs) "Pull the cord" else "End block",
            no = "Keep going",
        ) {
            prefs.leave(spend = costs)
            render()
            search?.refresh()
            tick.run()
        }
    }

    fun chooseSound() = sheet.show(
        "Sound",
        Sound.entries.map { sound ->
            Sheet.Option(sound.name.lowercase().replaceFirstChar { it.uppercase() }, selected = sound == prefs.sound) {
                prefs.sound = sound
                still.blocks.sync()
                render()
            }
        },
    )

    /** Opens the first of the phone lock's two switches that is still off. */
    fun openLockSettings() = Access.USAGE.request(this)

    fun explainParachutes() = sheet.show(
        "Parachutes  ·  ${prefs.parachutes().count}",
        emptyList(),
        "A parachute ends a block early: pause it, then tap the cross. You start with ${Parachutes.START}, " +
            "and each full week of your tower adds one. Settings can add more.\n\n" +
            "Pausing is free: it stops the clock and opens your phone, so that you can use an important app " +
            "and come back to pick the block up.\n\n" +
            "To leave blocks freely instead, change Ending early in Settings.",
    )

    /** Rounds, focus and break, changed where the timer is shown. */
    fun choosePomodoro() {
        sheet.custom("Pomodoro", null, close = "Done") { column ->
            fun row(name: String, choices: List<Int>, unit: String, read: () -> Int, save: (Int) -> Unit) {
                val value = style.text("${read()}$unit", Type.APP, style.colors.text).apply { gravity = Gravity.CENTER }
                fun step(by: Int) {
                    val at = choices.indexOf(read()).coerceAtLeast(0)
                    save(choices[(at + by).coerceIn(0, choices.lastIndex)])
                    value.text = "${read()}$unit"
                    render()
                }
                val line = screen.row().apply { gravity = Gravity.CENTER_VERTICAL }
                line.addView(style.text(name, Type.BODY), LinearLayout.LayoutParams(0, WRAP, 1f))
                line.addView(style.button("‹", Type.TITLE) { step(-1) }.apply { contentDescription = "$name less" },
                    dp(52), dp(52))
                line.addView(value, LinearLayout.LayoutParams(dp(92), WRAP))
                line.addView(style.button("›", Type.TITLE) { step(1) }.apply { contentDescription = "$name more" },
                    dp(52), dp(52))
                column.addView(line, MATCH, WRAP)
            }
            row("Rounds", Prefs.CYCLE_CHOICES, "", { prefs.pomodoroCycles }) { prefs.pomodoroCycles = it }
            row("Focus", Prefs.WORK_CHOICES, " min", { prefs.pomodoroWork }) { prefs.pomodoroWork = it }
            row("Break", Prefs.REST_CHOICES, " min", { prefs.pomodoroRest }) { prefs.pomodoroRest = it }
            column.addView(style.button("Sound: ${prefs.sound.name.lowercase().replaceFirstChar { it.uppercase() }}", Type.BODY) {
                chooseSound()
            }, MATCH, WRAP)
        }
    }

    // --- Gestures and menus ---

    fun onSwipe(direction: GestureLayout.Direction) {
        // During a block a swipe left or up goes to the apps that stay open.
        if (isLocked() && (direction == GestureLayout.Direction.LEFT || direction == GestureLayout.Direction.UP)) {
            return openAllowed()
        }
        when (direction) {
            GestureLayout.Direction.DOWN -> openSearch()
            GestureLayout.Direction.UP -> perform(prefs.swipeUp)
            GestureLayout.Direction.LEFT -> perform(prefs.swipeLeft)
            GestureLayout.Direction.RIGHT -> perform(prefs.swipeRight)
        }
    }

    fun onDoubleTap() = perform(prefs.doubleTap)


    /** Android offers launchers no public way to pull down notifications. */
    @SuppressLint("WrongConstant", "PrivateApi")
    private fun openNotifications() {
        runCatching {
            val bar = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar)
        }.onFailure { toast("Swipe from the top edge for notifications") }
    }

    private fun perform(action: String) {
        when (action) {
            GestureAction.SEARCH -> openSearch()
            GestureAction.ALL_APPS -> openSearch(allApps = true)
            GestureAction.NOTIFICATIONS -> openNotifications()
            GestureAction.SETTINGS -> openSettings()
            GestureAction.FOCUS -> if (isLocked()) requestLeave() else screen.show(Tab.SESSION)
            else -> {
                val key = GestureAction.appKey(action) ?: return
                val app = AppKey.resolveAll(listOf(key), apps.apps).firstOrNull()
                if (app != null) launch(app)
            }
        }
    }

    fun showHomeMenu() = sheet.show(
        "Still",
        listOf(
            Sheet.Option("Search apps") { openSearch() },
            Sheet.Option("All apps") { openSearch(allApps = true) },
            Sheet.Option("Calendar or widget") { editWidgets() },
            Sheet.Option("Settings") { openSettings() },
        ),
    )

    fun showAppMenu(app: AppEntry) {
        val options = ArrayList<Sheet.Option>()
        for (shortcut in shortcuts(app, MENU_SHORTCUTS)) {
            val title = (shortcut.longLabel ?: shortcut.shortLabel)?.toString() ?: continue
            options.add(Sheet.Option(title) { launchShortcut(app, shortcut) })
        }
        // With the app's own actions on top, the launcher's actions are set smaller.
        val small = options.isNotEmpty()
        fun option(title: String, selected: Boolean = false, action: () -> Unit) =
            options.add(Sheet.Option(title, selected, small = small, action = action))
        val idle = apps.loaded && prefs.session() == null
        if (idle) {
            val keys = favoriteKeys()
            val at = keys.indexOf(app.key)
            if (at < 0) {
                if (keys.size < Prefs.DOCK && app.key != apps.always.firstOrNull()?.key) option("Add to the dock") {
                    prefs.favorites = keys + app.key
                    onAppsChanged()
                }
            } else {
                if (at > 0) option("Move left in the dock") {
                    prefs.favorites = keys.toMutableList().apply { add(at - 1, removeAt(at)) }
                    onAppsChanged()
                }
                option("Remove from the dock") {
                    prefs.favorites = keys - app.key
                    onAppsChanged()
                }
            }
            // The allowed list is locked while a session runs.
            if (apps.always.none { it.key == app.key }) {
                val chosen = chosenKeys()
                val allowed = app.key in chosen
                option("Allow during blocks", allowed) {
                    prefs.allowed = if (allowed) chosen - app.key else chosen + app.key
                    onAppsChanged()
                }
            }
            val paused = app.key in prefs.paused
            option("Pause before opening", paused) {
                prefs.paused = if (paused) prefs.paused - app.key else prefs.paused + app.key
            }
            if (apps.isPersonal(app)) {
                val leftOut = prefs.leftOutOfRecents(app.key)
                option("Keep out of recent apps", leftOut) {
                    prefs.setLeftOutOfRecents(app.key, !leftOut)
                    if (!leftOut) Toast.makeText(this, swipeAway(app.label), Toast.LENGTH_LONG).show()
                }
            }
            option("Rename") { rename(app) }
            val hidden = app.key in prefs.hidden
            option(if (hidden) "Unhide" else "Hide from lists") {
                prefs.hidden = if (hidden) prefs.hidden - app.key else prefs.hidden + app.key
                onAppsChanged()
            }
        }
        option("App info") { if (!apps.showAppInfo(app)) toast("App info is not available") }
        sheet.show(app.label, options)
    }

    fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    fun requestDefault() = Access.HOME.request(this)

    fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_WIDGETS = "widgets"

        const val SIX_HOURS = 6 * 60 * 60 * 1000L
        const val STATE_TAB = "tab"
        const val MENU_SHORTCUTS = 4

        // Clear of search's bottom bar; below the status area.
        const val RAIL_BOTTOM_DP = 128
        const val RAIL_TOP_DP = 48
    }
}

object DefaultHome {
    private const val REQUEST = 41

    fun isDefault(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) return roles.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun request(activity: BaseActivity) {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = activity.getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                activity.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), REQUEST)
                return
            }
        }
        runCatching { activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            .onFailure {
                Toast.makeText(activity, "Open Android settings and choose a home app", Toast.LENGTH_LONG).show()
            }
    }
}

/** Android keeps a card it already lists, and no launcher can take it away. */
private fun swipeAway(label: String) = "If $label is already in recent apps, swipe its card away once."
