package app.still.launcher.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.SearchManager
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import app.still.launcher.Packs
import app.still.launcher.R
import app.still.launcher.block.Blocks
import app.still.launcher.block.Press
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.Event
import app.still.launcher.core.ExitRule
import app.still.launcher.core.FocusSession
import app.still.launcher.core.GestureAction
import app.still.launcher.core.Parachutes
import app.still.launcher.core.ScreenShape
import app.still.launcher.core.Sound
import app.still.launcher.core.Theme
import app.still.launcher.core.Visibility
import app.still.launcher.data.CalendarSource
import app.still.launcher.data.Prefs
import app.still.launcher.str
import java.time.LocalTime
import java.util.Date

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

    override fun onStart() {
        super.onStart()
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
        runCatching { startActivity(intent) }.onFailure { toast(str(R.string.no_app_can_open_this)) }
    }

    /** What stands in the middle of home: the calendar, or one widget from a work app. */
    fun editWidgets() {
        val choices = widgets.choices()
        val current = widgets.current()
        sheet.custom(
            str(R.string.calendar_or_widget),
            str(R.string.one_at_a_time_only_work),
        ) { column ->
            val calendar = style.column().also { style.tile(it, vertical = 8) }
            val built = str(R.string.still_s_calendar)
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
                column.addView(style.text(str(R.string.no_work_app_on_this_phone), Type.BODY, style.colors.muted).apply {
                    setPadding(style.inner, dp(14), style.inner, 0)
                })
            } else {
                column.addView(sheet.searchField(str(R.string.search_widgets)) { query ->
                    for ((group, words) in groups) group.isVisible(words.contains(query, ignoreCase = true))
                }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) })
            }
            for ((group, _) in groups) column.addView(group, MATCH, WRAP)
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        screen.wakeBunny()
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
        still.blocks.watcher = { tick.run() }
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
        still.watch.home()
    }

    override fun onPause() {
        resumed = false
        hinge.stop()
        still.blocks.homeInFront = false
        still.blocks.watcher = null
        still.watch.away()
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
        // Any app can send this, so it does nothing during a block.
        if (intent.getBooleanExtra(EXTRA_WIDGETS, false) && !isLocked()) editWidgets()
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
        celebrate()
    }

    private var celebrated = false

    /** A card, once, for a block that ran its full time. */
    private fun celebrate() {
        if (!prefs.completedNotice) {
            celebrated = false
        } else if (resumed && !celebrated) {
            celebrated = true
            sheet.show(
                str(R.string.session_complete),
                emptyList(),
                str(R.string.you_saw_it_through_the_focus),
            )
        }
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
     * The screen stays on while a running timer is on show, if wanted. On a charger during a
     * block it also turns with the phone, even with rotation locked, and the desk view stays on.
     */
    private fun fitDesk() {
        val session = prefs.session(System.currentTimeMillis())
        val on = plugged && prefs.deskCharging && session != null
        val watched = prefs.timerAwake && session != null && !session.paused && screen.showsTimer
        if (watched || (on && screen.desk)) {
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
        if (blocked) toast(str(R.string.not_allowed_during_this_block))
        return blocked
    }

    private fun remember(app: AppEntry) {
        // An app kept out of recent apps stays out of search's recently used ones too.
        if (prefs.recentsEnabled && !prefs.leftOutOfRecents(app.key)) {
            prefs.recents = (listOf(app.key) + prefs.recents.filterNot { it == app.key }).take(Prefs.MAX_RECENTS)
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
            if (apps.startShortcut(shortcut, null)) {
                still.watch.opened(app.packageName)
                remember(app)
            } else {
                toast(str(R.string.could_not_open_that_shortcut))
            }
        }
    }

    fun searchWeb(query: String) {
        if (query.isEmpty() || isLocked()) return
        val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
        runCatching { startActivity(intent) }.onFailure { toast(str(R.string.no_app_can_search_the_web)) }
    }

    fun launch(app: AppEntry, bounds: Rect? = null) {
        if (blocked(app)) return
        afterPause(app) {
            if (apps.launch(app, bounds)) {
                still.watch.opened(app.packageName)
                remember(app)
            } else {
                toast(str(R.string.could_not_open, app.label))
                apps.reload()
            }
        }
    }

    fun copy(value: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(str(R.string.result), value))
        // Android 13 and later says so itself.
        if (Build.VERSION.SDK_INT < 33) toast(str(R.string.copied_value, value))
    }

    // --- Clock ---

    private fun openSystem(intent: Intent) {
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast(str(R.string.no_app_for_that)) }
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
    fun addAllowed() = openSearch(allApps = true, hint = str(R.string.allow_during_blocks)) { app ->
        val keys = chosenKeys()
        when {
            app.key in keys -> toast(str(R.string.already_allowed, app.label))
            apps.always.any { it.key == app.key } -> toast(str(R.string.always_allowed, app.label))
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

    fun addFavorite() = openSearch(allApps = true, hint = str(R.string.add_to_the_dock)) { app ->
        val keys = favoriteKeys()
        if (app.key in keys) {
            toast(str(R.string.already_in_dock, app.label))
        } else {
            prefs.favorites = (keys + app.key).take(Prefs.DOCK)
            closeSearch()
            render()
        }
    }

    /** Asks for a name, then adds a list that starts as a copy of the default and selects it. */
    fun newList() {
        if (isLocked()) return toast(str(R.string.locked_during_a_block))
        sheet.custom(str(R.string.new_list), str(R.string.name_it_for_example_study)) { column ->
            val field = EditText(this).apply {
                style.apply(this, Type.APP, style.colors.text)
                isSingleLine = true
                filters = arrayOf(android.text.InputFilter.LengthFilter(app.still.launcher.core.Lists.NAME_LENGTH))
                background = style.card(style.colors.surface)
                setPadding(style.inner, dp(16), style.inner, dp(16))
            }
            column.addView(field, MATCH, WRAP)
            column.addView(style.pill(str(R.string.save), filled = true) {
                getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
                sheet.dismiss()
                if (prefs.addList(field.text.toString()) != null) allowedChanged()
            }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
            field.requestFocus()
            field.post { getSystemService(InputMethodManager::class.java).showSoftInput(field, 0) }
        }
    }

    fun confirmDeleteList(slot: Int) {
        if (isLocked() || slot == 0) return
        sheet.confirm(
            str(R.string.delete_list_question, prefs.listName(slot)),
            str(R.string.blocks_that_use_it_use_the_default),
            str(R.string.delete), str(R.string.keep),
        ) {
            prefs.deleteList(slot)
            allowedChanged()
        }
    }

    private fun rename(app: AppEntry) = sheet.custom(str(R.string.rename), str(R.string.leave_empty_to_use_the_app)) { column ->
        val field = EditText(this).apply {
            style.apply(this, Type.APP, style.colors.text)
            setText(app.label)
            isSingleLine = true
            background = style.card(style.colors.surface)
            setPadding(style.inner, dp(16), style.inner, dp(16))
            selectAll()
        }
        column.addView(field, MATCH, WRAP)
        column.addView(style.pill(str(R.string.save), filled = true) {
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
        if (!Press.start(prefs)) {
            sheet.show(
                str(R.string.parachute_needed),
                emptyList(),
                str(R.string.a_block_over_3_hours_needs),
            )
            render()
            return
        }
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
                str(R.string.no_parachutes),
                emptyList(),
                str(R.string.this_block_ends_when_its_time),
            )
            return
        }
        sheet.confirm(
            if (costs) str(R.string.use_a_parachute) else str(R.string.end_the_block),
            if (costs) str(R.string.you_have_parachutes, left)
            else str(R.string.only_the_time_already_done_is),
            yes = if (costs) str(R.string.pull_the_cord) else str(R.string.end_block),
            no = str(R.string.keep_going),
        ) {
            prefs.leave(spend = costs)
            render()
            search?.refresh()
            tick.run()
        }
    }

    fun chooseSound() = sheet.show(
        str(R.string.sound),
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
        str(R.string.parachutes_title, prefs.parachutes().count),
        emptyList(),
        str(R.string.parachutes_explain, Parachutes.START),
    )

    /** The label for the next block: none, one used before, or a new one. */
    private fun chooseLabel() {
        val options = ArrayList<Sheet.Option>()
        options.add(Sheet.Option(str(R.string.no_label), selected = prefs.nextLabel.isEmpty()) {
            prefs.nextLabel = ""
            choosePomodoro()
        })
        for (label in prefs.savedLabels) {
            options.add(Sheet.Option(label, selected = label == prefs.nextLabel) {
                prefs.nextLabel = label
                choosePomodoro()
            })
        }
        options.add(Sheet.Option(str(R.string.new_label)) { newLabel() })
        sheet.show(str(R.string.label), options)
    }

    private fun newLabel() = sheet.custom(str(R.string.new_label), str(R.string.what_is_this_block_for)) { column ->
        val field = EditText(this).apply {
            style.apply(this, Type.APP, style.colors.text)
            isSingleLine = true
            filters = arrayOf(android.text.InputFilter.LengthFilter(app.still.launcher.core.Labels.NAME_LENGTH))
            background = style.card(style.colors.surface)
            setPadding(style.inner, dp(16), style.inner, dp(16))
        }
        column.addView(field, MATCH, WRAP)
        column.addView(style.pill(str(R.string.save), filled = true) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
            prefs.nextLabel = field.text.toString()
            sheet.dismiss()
            choosePomodoro()
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        field.requestFocus()
        field.post { getSystemService(InputMethodManager::class.java).showSoftInput(field, 0) }
    }

    /** Rounds, focus and break, changed where the timer is shown. */
    fun choosePomodoro() {
        sheet.custom(str(R.string.pomodoro), null, close = str(R.string.done)) { column ->
            // A longer focus time or break can leave room for fewer rounds, so every figure is redrawn.
            val figures = mutableListOf<() -> Unit>()
            val minutes = { n: Int -> str(R.string.minutes_short, n) }
            // [off] is what a choice of nothing is called.
            fun row(name: String, choices: () -> List<Int>, unit: (Int) -> String, read: () -> Int, off: String? = null, save: (Int) -> Unit) {
                fun shown() = if (read() == 0 && off != null) off else unit(read())
                val value = style.text(shown(), Type.APP, style.colors.text).apply { gravity = Gravity.CENTER }
                figures.add { value.text = shown() }
                fun step(by: Int) {
                    val list = choices()
                    val at = list.indexOf(read()).coerceAtLeast(0)
                    save(list[(at + by).coerceIn(0, list.lastIndex)])
                    figures.forEach { it() }
                    render()
                }
                val line = screen.row().apply { gravity = Gravity.CENTER_VERTICAL }
                line.addView(style.text(name, Type.BODY), LinearLayout.LayoutParams(0, WRAP, 1f))
                line.addView(style.button("‹", Type.TITLE) { step(-1) }.apply { contentDescription = str(R.string.name_less, name) },
                    dp(52), dp(52))
                // At least this wide, so that the arrows do not move, and wider for large text.
                value.minWidth = dp(92)
                line.addView(value, WRAP, WRAP)
                line.addView(style.button("›", Type.TITLE) { step(1) }.apply { contentDescription = str(R.string.name_more, name) },
                    dp(52), dp(52))
                column.addView(line, MATCH, WRAP)
            }
            val fitting = { (1..FocusSession.maxCycles(prefs.pomodoroWork, prefs.pomodoroRest, prefs.pomodoroLong)).toList() }
            row(str(R.string.rounds), fitting, { "$it" }, { prefs.pomodoroRounds }) { prefs.pomodoroCycles = it }
            row(str(R.string.focus), { Prefs.WORK_CHOICES }, minutes, { prefs.pomodoroWork }) { prefs.pomodoroWork = it }
            row(str(R.string.break_label), { Prefs.REST_CHOICES }, minutes, { prefs.pomodoroRest }) { prefs.pomodoroRest = it }
            // After every fourth round; 0 leaves it out.
            row(str(R.string.long_break), { Prefs.LONG_CHOICES }, minutes, { prefs.pomodoroLong }, off = str(R.string.off)) { prefs.pomodoroLong = it }
            column.addView(style.button(str(R.string.sound_current, label(prefs.sound)), Type.BODY) {
                chooseSound()
            }, MATCH, WRAP)
            // What the next block is for. Time is added up under the label in Stats; nothing else uses it.
            if (!prefs.sessionOn) {
                column.addView(
                    style.button(
                        if (prefs.nextLabel.isEmpty()) str(R.string.label_none) else str(R.string.label_current, prefs.nextLabel),
                        Type.BODY,
                    ) { chooseLabel() },
                    MATCH, WRAP,
                )
            }
            // With more than one list of allowed apps, the next block's list is chosen here.
            if (!isLocked() && prefs.lists.size > 1) {
                val button = style.button(str(R.string.list_current, listTitle(prefs, prefs.currentList)), Type.BODY) {}
                button.setOnClickListener {
                    val lists = prefs.lists
                    prefs.selectList(lists[(lists.indexOf(prefs.currentList) + 1) % lists.size])
                    (it as android.widget.TextView).text = str(R.string.list_current, listTitle(prefs, prefs.currentList))
                    render()
                }
                column.addView(button, MATCH, WRAP)
            }
            // Routines are a tab that is off until asked for; this is where someone looking for them lands.
            if (!isLocked()) {
                val next = prefs.nextRoutine(System.currentTimeMillis())
                val when_ = next?.let {
                    java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm", Packs.locale))
                }
                column.addView(
                    style.button(
                        if (when_ == null) str(R.string.scheduled_blocks) else str(R.string.scheduled_blocks_next, when_),
                        Type.BODY,
                    ) {
                        sheet.dismiss()
                        prefs.routinesShown = true
                        still.blocks.changed()
                        screen.show(Tab.ROUTINES)
                    },
                    MATCH, WRAP,
                )
            }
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
        }.onFailure { toast(str(R.string.swipe_from_the_top_edge_for)) }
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
        str(R.string.still),
        listOf(
            Sheet.Option(str(R.string.search_apps)) { openSearch() },
            Sheet.Option(str(R.string.all_apps)) { openSearch(allApps = true) },
            Sheet.Option(str(R.string.calendar_or_widget)) { editWidgets() },
            Sheet.Option(str(R.string.settings)) { openSettings() },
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
                if (keys.size < Prefs.DOCK && app.key != apps.always.firstOrNull()?.key) option(str(R.string.add_to_the_dock)) {
                    prefs.favorites = keys + app.key
                    onAppsChanged()
                }
            } else {
                if (at > 0) option(str(R.string.move_left_in_the_dock)) {
                    prefs.favorites = keys.toMutableList().apply { add(at - 1, removeAt(at)) }
                    onAppsChanged()
                }
                option(str(R.string.remove_from_the_dock)) {
                    prefs.favorites = keys - app.key
                    onAppsChanged()
                }
            }
            // The allowed list is locked while a session runs.
            if (apps.always.none { it.key == app.key }) {
                val chosen = chosenKeys()
                val allowed = app.key in chosen
                option(str(R.string.allow_during_blocks), allowed) {
                    prefs.allowed = if (allowed) chosen - app.key else chosen + app.key
                    onAppsChanged()
                }
            }
            val paused = app.key in prefs.paused
            option(str(R.string.pause_before_opening), paused) {
                prefs.paused = if (paused) prefs.paused - app.key else prefs.paused + app.key
            }
            if (apps.isPersonal(app)) {
                val leftOut = prefs.leftOutOfRecents(app.key)
                option(str(R.string.keep_out_of_recent_apps), leftOut) {
                    prefs.setLeftOutOfRecents(app.key, !leftOut)
                    if (!leftOut) Toast.makeText(this, swipeAway(app.label), Toast.LENGTH_LONG).show()
                }
            }
            option(str(R.string.rename)) { rename(app) }
            val hidden = app.key in prefs.hidden
            option(if (hidden) str(R.string.unhide) else str(R.string.hide_from_lists)) {
                prefs.hidden = if (hidden) prefs.hidden - app.key else prefs.hidden + app.key
                onAppsChanged()
            }
        }
        option(str(R.string.app_info)) { if (!apps.showAppInfo(app)) toast(str(R.string.app_info_is_not_available)) }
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
                Toast.makeText(activity, str(R.string.open_android_settings_and_choose_a), Toast.LENGTH_LONG).show()
            }
    }
}

/** Android keeps a card it already lists, and no launcher can take it away. */
private fun swipeAway(label: String) = str(R.string.swipe_away, label)
