package app.still.launcher.ui

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.still.launcher.BuildConfig
import app.still.launcher.Packs
import app.still.launcher.R
import app.still.launcher.core.LanguagePack
import app.still.launcher.block.Blocks
import app.still.launcher.block.Chime
import app.still.launcher.core.Accent
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.BackupException
import app.still.launcher.core.ChimeTone
import app.still.launcher.core.ClockStyle
import app.still.launcher.core.ExitRule
import app.still.launcher.core.FocusSession
import app.still.launcher.core.Friction
import app.still.launcher.core.GestureAction
import app.still.launcher.core.MatchMode
import app.still.launcher.core.ResultOrder
import app.still.launcher.core.Sound
import app.still.launcher.core.TextSize
import app.still.launcher.core.Theme
import app.still.launcher.core.Typeface
import app.still.launcher.data.Prefs
import app.still.launcher.str
import java.io.ByteArrayOutputStream
import java.util.Locale

/** Rows of settings in sections, one section on screen at a time, with a search across all of them. */
class SettingsActivity : BaseActivity() {
    private lateinit var column: LinearLayout
    private lateinit var scroll: ScrollView
    /** The tile that the next rows join, or null to start a new one. */
    private var group: LinearLayout? = null
    /** The section being shown, or null for the list of them. */
    private var page: String? = null

    /** The open page's place in [sections], kept across a recreate: titles change with the language. */
    private var restorePage = -1
    private var query = ""
    private lateinit var title: TextView
    private lateinit var field: EditText
    private val sections = mutableListOf<String>()

    private val onAppsChanged: () -> Unit = { rebuild() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restorePage = savedInstanceState?.getInt(STATE_PAGE, -1) ?: -1
        column = style.column()
        // The header and search field stay put while the rows below them are rebuilt.
        val outer = style.column().apply {
            setPadding(style.edge, dp(24), style.edge, dp(48))
            header()
            field = searchField(style, str(R.string.search_settings)) {
                query = it
                filter()
            }
            addView(field, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })
            addView(column, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })
        }
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(outer, MATCH, WRAP)
        }
        root.addView(scroll, MATCH, MATCH)
        // A change of theme or font recreates the screen; stay where the user was.
        val y = savedInstanceState?.getInt(STATE_SCROLL) ?: 0
        if (y > 0) scroll.post { scroll.scrollTo(0, y) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SCROLL, scroll.scrollY)
        outState.putInt(STATE_PAGE, page?.let { sections.indexOf(it) } ?: -1)
    }

    override fun onStart() {
        super.onStart()
        apps.addListener(onAppsChanged)
    }

    override fun onResume() {
        super.onResume()
        still.blocks.changed()
        rebuild()
    }

    override fun onStop() {
        apps.removeListener(onAppsChanged)
        super.onStop()
    }

    override fun onBack() {
        when {
            query.isNotEmpty() -> field.setText("")
            page != null -> open(null)
            else -> finish()
        }
    }

    private fun open(name: String?) {
        page = name
        filter()
        scroll.scrollTo(0, 0)
    }

    private fun rebuild() {
        column.removeAllViews()
        group = null
        sections.clear()
        buildRoot()
        if (restorePage >= 0) {
            page = sections.getOrNull(restorePage)
            restorePage = -1
        }
        buildIndex()
        filter()
    }

    // --- Main page ---

    private fun buildRoot() {
        val session = prefs.session()
        val locked = session != null

        section(str(R.string.focus_timer))
        choice(str(R.string.pomodoro_focus), prefs.pomodoroWork, Prefs.WORK_CHOICES, { str(R.string.minutes_short, it) }, enabled = !locked) {
            prefs.pomodoroWork = it
        }
        choice(str(R.string.pomodoro_break), prefs.pomodoroRest, Prefs.REST_CHOICES, { str(R.string.minutes_short, it) }, enabled = !locked) {
            prefs.pomodoroRest = it
        }
        choice(str(R.string.long_break), prefs.pomodoroLong, Prefs.LONG_CHOICES, ::longBreak, enabled = !locked) {
            prefs.pomodoroLong = it
        }
        choice(str(R.string.pomodoro_rounds), prefs.pomodoroRounds,
            Prefs.CYCLE_CHOICES.filter { it <= FocusSession.maxCycles(prefs.pomodoroWork, prefs.pomodoroRest, prefs.pomodoroLong) }, { "$it" }, enabled = !locked) {
            prefs.pomodoroCycles = it
        }
        toggle(str(R.string.start_the_next_one_by_itself), prefs.autoStart, enabled = !locked,
            summary = str(R.string.off_each_break_and_focus_time)) { prefs.autoStart = it }
        choice(str(R.string.focus_sound), prefs.sound, Sound.entries, ::name) {
            prefs.sound = it
            still.blocks.sync()
        }
        choice(str(R.string.focus_sound_volume), prefs.soundVolume, Prefs.VOLUME_CHOICES, { "$it%" }) {
            prefs.soundVolume = it
            still.blocks.sync()
        }
        choice(str(R.string.break_sound), prefs.breakSound, Sound.entries, ::name) {
            prefs.breakSound = it
            still.blocks.sync()
        }
        choice(str(R.string.break_sound_volume), prefs.breakVolume, Prefs.VOLUME_CHOICES, { "$it%" }) {
            prefs.breakVolume = it
            still.blocks.sync()
        }
        toggle(str(R.string.chime_when_a_round_ends), prefs.chime, summary = str(R.string.a_few_soft_notes_at_the)) { prefs.chime = it }
        choice(str(R.string.chime_tone), prefs.chimeTone, ChimeTone.entries, ::name) {
            prefs.chimeTone = it
            Chime.play(it)
        }
        toggle(str(R.string.repeat_until_you_look), prefs.chimeRepeat,
            summary = str(R.string.sounds_and_buzzes_again_every_few)) {
            prefs.chimeRepeat = it
        }
        toggle(str(R.string.buzz_when_a_round_ends), prefs.vibrate, summary = str(R.string.a_short_vibration_silent_phones_stay)) { prefs.vibrate = it }
        choice(str(R.string.ending_early), prefs.exitRule, ExitRule.entries, {
            if (it == ExitRule.PARACHUTE) str(R.string.costs_a_parachute) else str(R.string.free)
        }, enabled = !locked) { prefs.exitRule = it }
        parachuteRow(enabled = !locked)
        toggle(str(R.string.pausing_opens_the_phone), prefs.pauseOpens, enabled = !locked,
            summary = str(R.string.pause_a_block_to_use_any)) { prefs.pauseOpens = it }
        toggle(str(R.string.keep_the_screen_on), prefs.timerAwake,
            summary = str(R.string.while_the_timer_runs_and_is)) { prefs.timerAwake = it }
        toggle(str(R.string.animate_the_bunny), prefs.bunnyMoves,
            summary = str(R.string.a_still_bunny_uses_less_battery)) { prefs.bunnyMoves = it }
        toggle(str(R.string.desk_clock_on_a_charger), prefs.deskCharging,
            summary = str(R.string.during_a_block_on_a_charger)) { prefs.deskCharging = it }
        if (Build.VERSION.SDK_INT >= 35) {
            toggle(str(R.string.grayscale_during_blocks), prefs.grayBlocks) {
                if (it && !still.blocks.canSilence) {
                    Access.DO_NOT_DISTURB.request(this)
                } else {
                    prefs.grayBlocks = it
                    still.blocks.sync()
                }
            }
        }

        section(str(R.string.during_a_block))
        toggle(str(R.string.music_apps_stay_open), prefs.music, enabled = !locked,
            summary = str(R.string.players_you_choose_on_the_allowed)) { prefs.music = it }
        toggle(str(R.string.banking_apps_stay_open), prefs.banking, enabled = !locked,
            summary = str(R.string.apps_that_take_payments_so_you)) { prefs.banking = it }
        toggle(str(R.string.only_allowed_apps_may_notify), prefs.silence, enabled = !locked,
            summary = str(R.string.hides_notifications_from_other_apps_and)) {
            prefs.silence = it
            still.blocks.sync()
        }
        toggle(str(R.string.allowed_apps_tab), prefs.allowedShown) { prefs.allowedShown = it }
        toggle(str(R.string.routines_tab), prefs.routinesShown, enabled = !locked,
            summary = str(R.string.with_a_tab_off_touch_and)) {
            prefs.routinesShown = it
            still.blocks.changed()
        }
        note(str(R.string.phone_lock_disclaimer))

        section(str(R.string.permissions))
        note(str(R.string.every_one_is_optional_and_still))
        for (access in Access.offered()) {
            val on = access.granted(this)
            row(access.title, if (on) str(R.string.allowed_why, access.why) else str(R.string.not_allowed_why, access.why),
                enabled = !locked || !on) { access.request(this) }
        }

        section(str(R.string.friction_and_screen_time))
        toggle(str(R.string.screen_time_in_stats), prefs.screenTime,
            summary = str(R.string.kept_on_this_phone_android_holds)) {
            prefs.screenTime = it
            if (!it) still.screenTime.clear() else if (!Blocks.usageAllowed(this)) Access.USAGE.request(this)
        }
        toggle(str(R.string.slow_down_distracting_apps), prefs.frictionOnDistracting,
            summary = str(R.string.a_short_wait_before_they_open)) { prefs.frictionOnDistracting = it }
        toggle(str(R.string.longer_wait_with_each_open), prefs.risingPause) { prefs.risingPause = it }
        toggle(str(R.string.ask_what_for), prefs.askWhy) { prefs.askWhy = it }
        choice(str(R.string.daily_limit), prefs.dailyLimit, Friction.LIMIT_CHOICES, { if (it == 0) str(R.string.off) else str(R.string.minutes_short, it) }) {
            prefs.dailyLimit = it
            if (it > 0 && !Blocks.usageAllowed(this)) Access.USAGE.request(this)
        }
        toggle(str(R.string.ask_when_opened_another_way), prefs.recentsGate,
            summary = str(R.string.an_app_with_a_wait_opened)) {
            prefs.recentsGate = it
        }

        section(str(R.string.appearance))
        choice(str(R.string.theme), prefs.theme, Theme.entries, {
            when (it) {
                Theme.AUTO -> str(R.string.auto_by_time)
                Theme.SYSTEM -> str(R.string.follow_phone)
                else -> name(it)
            }
        }) {
            prefs.theme = it
            recreate()
        }
        if (prefs.theme == Theme.AUTO) {
            choice(str(R.string.dark_from), prefs.darkFrom, Prefs.HALF_HOURS, ::clock) {
                prefs.darkFrom = it
                recreate()
            }
            choice(str(R.string.light_from), prefs.lightFrom, Prefs.HALF_HOURS, ::clock) {
                prefs.lightFrom = it
                recreate()
            }
        }
        if (prefs.theme == Theme.SYSTEM) {
            note(str(R.string.follows_the_phone_s_dark_theme))
        }
        choice(str(R.string.accent_colour), prefs.accent, Accent.entries, ::name) {
            prefs.accent = it
            recreate()
        }
        choice(str(R.string.typeface), prefs.typeface, Typeface.entries, {
            when (it) {
                else -> name(it)
            }
        }) {
            prefs.typeface = it
            recreate()
        }
        choice(str(R.string.text_size), prefs.textSize, TextSize.entries, ::name) {
            prefs.textSize = it
            recreate()
        }

        row(str(R.string.plain_wallpaper_in_the_theme_colour), str(R.string.set)) {
            sheet.confirm(
                str(R.string.replace_your_wallpaper),
                str(R.string.the_home_screen_wallpaper_becomes_one),
                yes = str(R.string.replace_it), no = str(R.string.keep_mine),
            ) { setPlainWallpaper() }
        }

        toggle(str(R.string.tap_feedback), prefs.haptics, summary = str(R.string.a_light_tick_on_buttons_and)) {
            prefs.haptics = it
            Haptics.enabled = it
        }

        section(str(R.string.home_screen))
        row(str(R.string.calendar_or_widget), "") {
            startActivity(Intent(this, HomeActivity::class.java).putExtra(HomeActivity.EXTRA_WIDGETS, true))
        }
        row(str(R.string.dock_apps), "${dockApps().size}") { showDock() }
        toggle(str(R.string.plain_dock_icons), prefs.plainIcons) { prefs.plainIcons = it }
        row(str(R.string.kept_out_of_recent_apps), "${personalApps().count { prefs.leftOutOfRecents(it.key) }}") { showOffRecents() }
        choice(str(R.string.figures), prefs.clockStyle, ClockStyle.entries, {
            if (it == ClockStyle.TYPE) str(R.string.typeface) else name(it)
        }) { prefs.clockStyle = it }
        toggle(str(R.string.date_and_time_line), prefs.showDate) { prefs.showDate = it }
        toggle(str(R.string.battery_percentage), prefs.showBattery) { prefs.showBattery = it }
        toggle(str(R.string.letter_rail_in_all_apps), prefs.letterRail) { prefs.letterRail = it }

        section(str(R.string.search_and_gestures))
        toggle(str(R.string.recently_used_apps), prefs.recentsEnabled) {
            prefs.recentsEnabled = it
            if (!it) prefs.recents = emptyList()
        }
        toggle(str(R.string.app_icons), prefs.searchIcons) { prefs.searchIcons = it }
        choice(str(R.string.result_order), prefs.resultOrder, ResultOrder.entries, {
            if (it == ResultOrder.BEST_MATCH) str(R.string.best_match) else str(R.string.a_to_z)
        }) { prefs.resultOrder = it }
        choice(str(R.string.matching), prefs.matchMode, MatchMode.entries, {
            if (it == MatchMode.ANYWHERE) str(R.string.anywhere_in_name) else str(R.string.start_of_words)
        }) { prefs.matchMode = it }
        toggle(str(R.string.open_keyboard_automatically), prefs.autoKeyboard) { prefs.autoKeyboard = it }
        toggle(str(R.string.open_a_single_match_at_once), prefs.autoOpenSingle) { prefs.autoOpenSingle = it }
        row(str(R.string.hidden_apps), "${prefs.hidden.size}", enabled = prefs.hidden.isNotEmpty()) { showHidden() }

        row(str(R.string.swipe_down), str(R.string.search), enabled = false)
        row(str(R.string.touch_and_hold), str(R.string.menu), enabled = false)
        gesture(str(R.string.double_tap), prefs.doubleTap) { prefs.doubleTap = it }
        gesture(str(R.string.swipe_up), prefs.swipeUp) { prefs.swipeUp = it }
        gesture(str(R.string.swipe_left), prefs.swipeLeft) { prefs.swipeLeft = it }
        gesture(str(R.string.swipe_right), prefs.swipeRight) { prefs.swipeRight = it }

        section(str(R.string.language))
        languageRows()

        section(str(R.string.backup_and_reset))
        row(str(R.string.back_up_settings), str(R.string.save_a_file_you_can_restore)) { pickBackupTarget() }
        row(str(R.string.restore_settings), if (locked) str(R.string.locked_during_a_block) else str(R.string.load_a_saved_file), enabled = !locked) { pickBackupSource() }
        row(str(R.string.set_up_still), str(R.string.go_through_the_first_run_screen)) { startActivity(Intent(this, SetupActivity::class.java)) }
        row(str(R.string.reset_preferences), if (locked) str(R.string.locked_during_a_block) else str(R.string.clear_every_setting), enabled = !locked, color = style.colors.accent) {
            sheet.confirm(
                str(R.string.reset_preferences_2),
                str(R.string.all_settings_allowed_apps_routines_and),
                yes = str(R.string.reset), no = str(R.string.cancel),
            ) {
                prefs.reset()
                still.screenTime.clear()
                apps.reload()
                recreate()
            }
        }

        section(str(R.string.about))
        row(str(R.string.privacy_policy), str(R.string.what_still_reads_and_keeps)) { openPrivacyPolicy() }
        row(str(R.string.about), str(R.string.licences_and_what_still_is)) {
            sheet.show(
                str(R.string.about_still),
                emptyList(),
                str(R.string.a_launcher_for_choosing_apps_on),
            )
        }
        row(str(R.string.version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", enabled = false)
    }

    private fun longBreak(minutes: Int) = if (minutes == 0) str(R.string.off) else str(R.string.minutes_short, minutes)

    private fun name(value: Enum<*>) = label(value)

    private fun LinearLayout.header() {
        // The same round back button as the tower's.
        addView(IconView(context, Icon.BACK, style.colors.text).apply {
            background = style.pressable(style.colors.surface, dp(22).toFloat())
            isFocusable = true
            contentDescription = str(R.string.back)
            setOnClickListener { onBack() }
        }, dp(TOUCH), dp(TOUCH))
        title = style.text(str(R.string.settings), Type.TITLE).apply {
            typeface = style.strong
            setPadding(style.inner, dp(20), style.inner, 0)
        }
        addView(title)
    }

    /** What the filter needs to know about each view in the list. */
    private class Mark(val section: String?, val words: String = "")

    private fun section(name: String) {
        group = null
        sections.add(name)
        column.addView(style.label(name).apply {
            setPadding(style.inner, dp(28), style.inner, dp(10))
            tag = Mark(name)
        })
    }

    /** The first page: the sections, to be opened one at a time. */
    private fun buildIndex() {
        group = null
        val tile = style.column().apply {
            style.tile(this, vertical = 6)
            tag = INDEX
        }
        for (name in sections) {
            val (icon, summary) = describe(name)
            val line = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(64)
                isFocusable = true
                background = style.pressable(0, 0f)
                contentDescription = "$name, $summary"
                setOnClickListener {
                    Haptics.tap(it)
                    open(name)
                }
                addView(IconView(context, icon, style.colors.text, 22), dp(40), dp(40))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(style.text(name, Type.BODY).apply { typeface = style.strong })
                    addView(style.text(summary, Type.LABEL, style.colors.muted).apply {
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setPadding(0, dp(3), 0, 0)
                    })
                }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(8) })
            }
            tile.addView(line, MATCH, WRAP)
        }
        column.addView(tile, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    /** The icon and the one line, like Android's, that say what a section holds and how it is set. */
    private fun describe(name: String): Pair<Icon, String> = when (name) {
        str(R.string.focus_timer) -> Icon.TIMER to
            str(R.string.focus_summary, prefs.pomodoroRounds, prefs.pomodoroWork, prefs.pomodoroRest)
        str(R.string.during_a_block) -> Icon.BAG to
            str(R.string.block_summary, str(if (prefs.music) R.string.state_on else R.string.state_off), str(if (prefs.banking) R.string.state_on else R.string.state_off), str(if (prefs.silence) R.string.state_hidden else R.string.state_shown))
        str(R.string.permissions) -> Icon.SHIELD to
            str(R.string.permissions_summary, Access.offered().count { it.granted(this) }, Access.offered().size)
        str(R.string.friction_and_screen_time) -> Icon.STATS to
            if (prefs.dailyLimit == 0) str(R.string.waits_before_distracting_apps) else str(R.string.daily_limit_summary, prefs.dailyLimit)
        str(R.string.appearance) -> Icon.SUN to str(R.string.appearance_summary, name(prefs.theme), name(prefs.accent).lowercase())
        str(R.string.home_screen) -> Icon.HOME to str(R.string.dock_clock_widget_recent_apps)
        str(R.string.search_and_gestures) -> Icon.SEARCH to str(R.string.result_order_matching_swipes)
        str(R.string.backup_and_reset) -> Icon.SAVE to str(R.string.back_up_restore_reset)
        else -> Icon.INFO to str(R.string.about_summary, BuildConfig.VERSION_NAME)
    }

    /**
     * Shows the section that is open, or the list of sections, or, while searching, every row
     * whose name, value or section has the words.
     */
    private fun filter() {
        val searching = query.isNotEmpty()
        field.isVisible(searching || page == null)
        title.text = page.takeUnless { searching } ?: str(R.string.settings)
        var section = ""
        var heading: View? = null
        for (i in 0 until column.childCount) {
            val view = column.getChildAt(i)
            val mark = view.tag as? Mark
            when {
                view.tag == INDEX -> view.isVisible(!searching && page == null)
                mark?.section != null -> {
                    section = mark.section
                    heading = view
                    view.isVisible(false)
                }
                view is LinearLayout -> {
                    var any = false
                    for (j in 0 until view.childCount) {
                        val row = view.getChildAt(j)
                        val show = if (searching) {
                            (row.tag as? Mark)?.words.orEmpty().contains(query, ignoreCase = true) ||
                                section.contains(query, ignoreCase = true)
                        } else {
                            section == page
                        }
                        row.isVisible(show)
                        any = any || show
                    }
                    view.isVisible(any)
                    // Only search results need telling which section they are from.
                    if (any && searching) heading?.isVisible(true)
                }
                // Notes.
                else -> view.isVisible(!searching && section == page)
            }
        }
    }

    private fun newGroup() = style.column().also {
        style.tile(it, vertical = 6)
        column.addView(it, MATCH, WRAP)
        group = it
    }

    private fun dockApps() =
        AppKey.resolveAll(prefs.favorites, apps.apps).filter { it.key != apps.always.firstOrNull()?.key }

    private fun saveDock(next: List<AppEntry>) {
        prefs.favorites = next.map { it.key }
        recreate()
    }

    /** The dock from left to right; touch an app to move or remove it. */
    private fun showDock() {
        val chosen = dockApps()
        val options = chosen.map { app -> Sheet.Option(app.label) { showDockApp(app) } }.toMutableList()
        if (chosen.size < Prefs.DOCK) {
            options.add(Sheet.Option(str(R.string.add_an_app), small = true) {
                val phone = apps.always.firstOrNull()?.key
                val others = apps.apps.filter { app -> app.key != phone && chosen.none { it.key == app.key } }
                val adds = others.map { app -> Sheet.Option(app.label) { saveDock(chosen + app) } }
                sheet.show(str(R.string.add_to_the_dock), adds, searchable = true)
            })
        }
        val full = str(R.string.the_dock_is_full_remove_one).takeIf { chosen.size >= Prefs.DOCK }
        sheet.show(str(R.string.dock_left_to_right), options, full)
    }

    private fun showDockApp(app: AppEntry) {
        val chosen = dockApps()
        val at = chosen.indexOfFirst { it.key == app.key }
        if (at < 0) return
        fun moved(to: Int) = chosen.toMutableList().apply { add(to, removeAt(at)) }
        val options = ArrayList<Sheet.Option>()
        if (at > 0) options.add(Sheet.Option(str(R.string.move_left)) { saveDock(moved(at - 1)) })
        if (at < chosen.lastIndex) options.add(Sheet.Option(str(R.string.move_right)) { saveDock(moved(at + 1)) })
        options.add(Sheet.Option(str(R.string.remove_from_the_dock)) { saveDock(chosen - app) })
        sheet.show(app.label, options)
    }

    private fun personalApps() = apps.apps.filter(apps::isPersonal)

    /** Every app, the chosen ones first; a touch switches one without closing the list. */
    private fun showOffRecents() {
        val sorted = personalApps().sortedBy { !prefs.leftOutOfRecents(it.key) }
        sheet.custom(
            str(R.string.kept_out_of_recent_apps),
            str(R.string.touch_an_app_to_add_or),
            close = str(R.string.done),
        ) { column ->
            val list = style.column().also { style.tile(it, vertical = 8) }
            val buttons = ArrayList<Pair<View, String>>()
            column.addView(sheet.searchField(str(R.string.search_apps)) { typed ->
                for ((button, name) in buttons) button.isVisible(name.contains(typed, ignoreCase = true))
            }, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(10) })
            for (app in sorted) {
                val button = style.button(app.label, Type.APP, style.colors.text) {}
                fun show() {
                    val chosen = prefs.leftOutOfRecents(app.key)
                    button.text = if (chosen) style.withPoint(app.label) else app.label
                    button.isSelected = chosen
                }
                button.setOnClickListener {
                    prefs.setLeftOutOfRecents(app.key, !prefs.leftOutOfRecents(app.key))
                    show()
                    rebuild()
                }
                show()
                buttons.add(button to app.label)
                list.addView(button, MATCH, WRAP)
            }
            column.addView(list, MATCH, WRAP)
        }
    }

    private fun setPlainWallpaper() {
        val size = resources.displayMetrics
        val bitmap = Bitmap.createBitmap(size.widthPixels, size.heightPixels, Bitmap.Config.RGB_565)
        bitmap.eraseColor(style.colors.background)
        val done = runCatching {
            WallpaperManager.getInstance(this).setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
        }.isSuccess
        Toast.makeText(this, if (done) str(R.string.wallpaper_set) else str(R.string.could_not_set_the_wallpaper), Toast.LENGTH_SHORT).show()
    }

    private fun note(text: String) {
        group = null
        column.addView(style.text(text, Type.LABEL, style.colors.muted).apply {
            setLineSpacing(0f, 1.35f)
            setPadding(style.inner, dp(10), style.inner, dp(10))
        })
    }

    private fun row(
        title: String,
        value: String,
        enabled: Boolean = true,
        color: Int = style.colors.text,
        control: View? = null,
        summary: String? = null,
        onClick: () -> Unit = {},
    ) {
        val name = style.text(title, Type.BODY)
        name.setTextColor(style.pressColors(if (enabled || control != null) color else style.colors.muted))
        name.isDuplicateParentStateEnabled = true
        // As in Android's own settings: the title, and under it what it is set to.
        val under = summary ?: value.takeIf { control == null && it.isNotEmpty() }
        val text = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(name)
            if (under != null) {
                addView(style.text(under, Type.LABEL, style.colors.muted).apply {
                    setLineSpacing(0f, 1.25f)
                    setPadding(0, dp(3), 0, 0)
                })
            }
        }
        val line = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(0, dp(8), 0, dp(8))
            addView(text, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(16) })
            control?.let { addView(it, WRAP, WRAP) }
            contentDescription = listOfNotNull(title, under ?: value.takeIf { it.isNotEmpty() }).joinToString(", ")
            tag = Mark(null, "$title $value ${summary.orEmpty()}")
        }
        if (enabled) {
            line.isFocusable = true
            line.setOnClickListener { onClick() }
        }
        (group ?: newGroup()).addView(line, MATCH, WRAP)
    }

    private fun clock(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    private fun permission(title: String, granted: Boolean, enabled: Boolean, open: () -> Unit) =
        row(title, if (granted) str(R.string.allowed) else str(R.string.tap_to_allow), enabled = enabled, onClick = open)

    /** The count with a button either side. */
    private fun parachuteRow(enabled: Boolean) {
        val control = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fun step(label: String, by: Int, description: String) = style.text(label, Type.APP).apply {
            gravity = Gravity.CENTER
            background = style.pressable(style.colors.raised, dp(18).toFloat())
            contentDescription = description
            alpha = if (enabled) 1f else 0.4f
            if (enabled) {
                isFocusable = true
                setOnClickListener {
                    prefs.adjustParachutes(by)
                    rebuild()
                }
            }
        }
        control.addView(step("−", -1, str(R.string.one_parachute_fewer)), dp(TOUCH), dp(TOUCH))
        control.addView(style.text("${prefs.parachutes().count}", Type.BODY).apply { gravity = Gravity.CENTER }, dp(48), WRAP)
        control.addView(step("+", 1, str(R.string.one_parachute_more)), dp(TOUCH), dp(TOUCH))
        row(str(R.string.parachutes), "", enabled = false, color = style.colors.text, control = control)
    }

    private fun toggle(
        title: String,
        value: Boolean,
        enabled: Boolean = true,
        summary: String? = null,
        onChange: (Boolean) -> Unit,
    ) {
        row(title, if (value) str(R.string.on) else str(R.string.off), enabled = enabled, control = Switch(this, style.colors, value), summary = summary) {
            onChange(!value)
            rebuild()
        }
    }

    private fun <T> choice(
        title: String,
        current: T,
        options: List<T>,
        label: (T) -> String,
        enabled: Boolean = true,
        onChange: (T) -> Unit,
    ) {
        row(title, label(current), enabled = enabled) {
            sheet.show(title, options.map { option ->
                Sheet.Option(label(option), selected = option == current) {
                    onChange(option)
                    rebuild()
                }
            })
        }
    }

    private fun showHidden() {
        val hidden = AppKey.resolveAll(prefs.hidden, apps.apps)
        val options = hidden.map { app ->
            Sheet.Option(app.label) {
                prefs.hidden = prefs.hidden - app.key
                rebuild()
            }
        }
        sheet.show(str(R.string.tap_to_show_again), options, searchable = true)
    }

    private fun gesture(title: String, current: String, onChange: (String) -> Unit) {
        fun describe(action: String): String = when (action) {
            GestureAction.SEARCH -> str(R.string.search)
            GestureAction.SETTINGS -> str(R.string.settings)
            GestureAction.FOCUS -> str(R.string.go_to_the_timer)
            GestureAction.ALL_APPS -> str(R.string.all_apps)
            GestureAction.NOTIFICATIONS -> str(R.string.notifications)
            GestureAction.LOCK -> str(R.string.turn_screen_off)
            else -> {
                val key = GestureAction.appKey(action)
                val app = key?.let { AppKey.resolveAll(listOf(it), apps.apps).firstOrNull() }
                app?.let { str(R.string.open_app_gesture, it.label) } ?: str(R.string.nothing_gesture)
            }
        }
        row(title, describe(current)) {
            val options = GestureAction.FIXED.map { action ->
                Sheet.Option(describe(action), selected = action == current) {
                    onChange(action)
                    rebuild()
                }
            } + Sheet.Option(str(R.string.open_an_app), selected = GestureAction.appKey(current) != null) {
                chooseApp(title) {
                    onChange(GestureAction.app(it.key))
                    rebuild()
                }
            }
            sheet.show(title, options)
        }
    }

    private fun chooseApp(title: String, onChosen: (AppEntry) -> Unit) {
        val options = apps.apps.map { app -> Sheet.Option(app.label) { onChosen(app) } }
        sheet.show(str(R.string.title_opens, title), options, searchable = true)
    }

    // --- Language ---

    private fun languageRows() {
        val stored = Packs.stored(this)
        val using = Packs.active
        row(str(R.string.language), using?.name ?: str(R.string.language_built_in), summary = str(R.string.language_summary)) {
            val options = buildList {
                add(Sheet.Option(str(R.string.use_english), selected = using == null) { Packs.enable(this@SettingsActivity, false); recreate() })
                if (stored != null) {
                    add(Sheet.Option(str(R.string.use_language, stored.name), selected = using != null) { Packs.enable(this@SettingsActivity, true); recreate() })
                }
                add(Sheet.Option(str(R.string.add_language_pack)) { pickLanguageFile() })
                add(Sheet.Option(str(R.string.get_language_packs)) { openLanguageDownloads() })
                if (stored != null) {
                    add(Sheet.Option(str(R.string.remove_language_pack, stored.name), color = style.colors.accent) {
                        Packs.remove(this@SettingsActivity)
                        toast(str(R.string.language_removed))
                        recreate()
                    })
                }
            }
            sheet.show(str(R.string.language), options)
        }
    }

    private fun pickLanguageFile() = startPicker(
        // Some file providers label an unknown extension as plain bytes, so accept any type and validate.
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
        REQUEST_LANGUAGE,
    )

    // Still has no network access: the browser downloads the file and the file picker hands it over.
    private fun openLanguageDownloads() {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LANGUAGE_DOWNLOADS))) }
            .onFailure { toast(str(R.string.could_not_open, str(R.string.language))) }
    }

    private fun readLanguage(uri: Uri) {
        Thread {
            val text = runCatching {
                contentResolver.openInputStream(uri)!!.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        check(out.size() <= LanguagePack.MAX_BYTES)
                    }
                    out.toString("UTF-8")
                }
            }.getOrNull()
            val pack = text?.let { runCatching { Packs.install(this, it) }.getOrNull() }
            runOnUiThread {
                if (pack == null) {
                    toast(str(R.string.language_file_bad))
                } else {
                    toast(str(R.string.language_added, pack.name))
                    recreate()
                }
            }
        }.start()
    }

    // --- System ---

    // The system file picker grants access to the one chosen file: no storage permission.
    private fun pickBackupTarget() = startPicker(
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json").putExtra(Intent.EXTRA_TITLE, "still-backup.json"),
        REQUEST_BACKUP,
    )

    private fun pickBackupSource() = startPicker(
        // Some file providers label .json as plain bytes, so accept any type and validate.
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
        REQUEST_RESTORE,
    )

    private fun startPicker(intent: Intent, request: Int) {
        runCatching { startActivityForResult(intent, request) }
            .onFailure { toast(str(R.string.this_device_has_no_file_picker)) }
    }

    @Deprecated("Framework result API; avoids an AndroidX dependency")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQUEST_BACKUP -> writeBackup(uri)
            REQUEST_RESTORE -> readBackup(uri)
            REQUEST_LANGUAGE -> readLanguage(uri)
        }
    }

    // File access runs off the main thread: a document provider may be slow.
    private fun writeBackup(uri: Uri) {
        val json = prefs.exportBackup()
        Thread {
            val ok = runCatching {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
            }.isSuccess
            runOnUiThread { toast(if (ok) str(R.string.settings_backed_up) else str(R.string.could_not_write_the_backup)) }
        }.start()
    }

    private fun readBackup(uri: Uri) {
        Thread {
            val json = runCatching {
                contentResolver.openInputStream(uri)!!.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        check(out.size() <= MAX_BACKUP_BYTES)
                    }
                    out.toString("UTF-8")
                }
            }.getOrNull()
            runOnUiThread {
                when {
                    json == null -> toast(str(R.string.could_not_read_that_file))
                    prefs.session() != null -> toast(str(R.string.end_the_block_before_restoring))
                    else -> try {
                        prefs.importBackup(json)
                        // Lists the apps again, which fills the first bag from an older backup.
                        apps.reload()
                        toast(str(R.string.settings_restored))
                        recreate()
                    } catch (e: BackupException) {
                        toast(
                            when (e.message) {
                                "Not a Still backup file" -> str(R.string.backup_not_still)
                                "Backup is from a newer version" -> str(R.string.backup_newer)
                                "Backup contains no settings" -> str(R.string.backup_empty)
                                "File is damaged or not a backup" -> str(R.string.backup_damaged)
                                else -> str(R.string.invalid_backup)
                            },
                        )
                    }
                }
            }
        }.start()
    }

    private fun toast(message: String) =
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()

    companion object {
        private const val STATE_SCROLL = "scroll"
        private const val STATE_PAGE = "page"
        private const val INDEX = "index"
        private const val REQUEST_BACKUP = 1
        private const val REQUEST_RESTORE = 2
        private const val REQUEST_LANGUAGE = 3
        private const val LANGUAGE_DOWNLOADS = "https://github.com/SarangVehale/still-launcher/releases/latest"
        private const val MAX_BACKUP_BYTES = 256 * 1024
    }
}
