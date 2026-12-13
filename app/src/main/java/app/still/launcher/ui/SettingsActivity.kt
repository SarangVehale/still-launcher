package app.still.launcher.ui

import android.graphics.Bitmap
import android.app.WallpaperManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import app.still.launcher.BuildConfig
import app.still.launcher.block.Blocks
import app.still.launcher.data.Prefs
import app.still.launcher.core.Sound
import app.still.launcher.core.Accent
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.ClockStyle
import app.still.launcher.core.ExitRule
import app.still.launcher.core.Friction
import app.still.launcher.core.BackupException
import app.still.launcher.core.GestureAction
import app.still.launcher.core.MatchMode
import app.still.launcher.core.ResultOrder
import app.still.launcher.core.TextSize
import app.still.launcher.core.Theme
import app.still.launcher.core.Typeface
import java.io.ByteArrayOutputStream
import java.util.Locale

/** One scrolling list of text rows. */
class SettingsActivity : BaseActivity() {
    private lateinit var column: LinearLayout
    private lateinit var scroll: ScrollView
    /** The tile that the next rows join, or null to start a new one. */
    private var group: LinearLayout? = null

    private val onAppsChanged: () -> Unit = { rebuild() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = style.column().apply { setPadding(style.edge, dp(24), style.edge, dp(48)) }
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(column, MATCH, WRAP)
        }
        root.addView(scroll, MATCH, MATCH)
        // A change of theme or font recreates the screen; stay where the user was.
        val y = savedInstanceState?.getInt(STATE_SCROLL) ?: 0
        if (y > 0) scroll.post { scroll.scrollTo(0, y) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SCROLL, scroll.scrollY)
    }

    override fun onStart() {
        super.onStart()
        apps.addListener(onAppsChanged)
    }

    override fun onResume() {
        super.onResume()
        still.blocks.changed()
        showStatusBar(!prefs.hideStatusBar)
        rebuild()
    }

    override fun onStop() {
        apps.removeListener(onAppsChanged)
        super.onStop()
    }

    override fun onBack() = finish()

    private fun rebuild() {
        column.removeAllViews()
        group = null
        buildRoot()
    }

    // --- Main page ---

    private fun buildRoot() {
        val session = prefs.session()
        header("Settings") { finish() }

        section("Blocks")
        val locked = session != null
        // Loosening the exit rule during a block would defeat it.
        choice("Ending early", prefs.exitRule, ExitRule.entries, {
            if (it == ExitRule.PARACHUTE) "Costs a parachute" else "Free"
        }, enabled = !locked) { prefs.exitRule = it }
        // The lock cannot be loosened from inside a block.
        permission("Phone lock: usage access", Blocks.usageAllowed(this), !locked) { Access.USAGE.request(this) }
        toggle("Music apps stay open", prefs.music, enabled = !locked) { prefs.music = it }
        toggle("Banking apps stay open", prefs.banking, enabled = !locked) { prefs.banking = it }
        toggle("Only allowed apps may notify", prefs.silence, enabled = !locked) {
            prefs.silence = it
            still.blocks.sync()
        }
        if (prefs.silence) {
            permission("Notification access", Access.NOTIFICATIONS.granted(this), !locked) {
                Access.NOTIFICATIONS.request(this)
            }
            permission("Do Not Disturb access", Access.DO_NOT_DISTURB.granted(this), !locked) {
                Access.DO_NOT_DISTURB.request(this)
            }
        }
        choice("Sound", prefs.sound, Sound.entries, ::name) {
            prefs.sound = it
            still.blocks.sync()
        }
        choice("Pomodoro focus", prefs.pomodoroWork, Prefs.WORK_CHOICES, { "$it min" }, enabled = !locked) {
            prefs.pomodoroWork = it
        }
        choice("Pomodoro break", prefs.pomodoroRest, Prefs.REST_CHOICES, { "$it min" }, enabled = !locked) {
            prefs.pomodoroRest = it
        }
        choice("Pomodoro cycles", prefs.pomodoroCycles, Prefs.CYCLE_CHOICES, { "$it" }, enabled = !locked) {
            prefs.pomodoroCycles = it
        }
        parachuteRow(enabled = !locked)
        toggle("Desk clock on a charger", prefs.deskCharging) { prefs.deskCharging = it }
        note("During a block on a charger, the screen turns with the phone, and sideways it stays on as a desk clock.")
        if (Build.VERSION.SDK_INT >= 35) {
            toggle("Grayscale during blocks", prefs.grayBlocks) {
                if (it && !still.blocks.canSilence) {
                    Access.DO_NOT_DISTURB.request(this)
                } else {
                    prefs.grayBlocks = it
                    still.blocks.sync()
                }
            }
            note("Turns the whole screen grey while a block runs, and back to colour in a break. Uses Do Not Disturb access.")
        }
        toggle("Allowed apps tab", prefs.allowedShown) { prefs.allowedShown = it }
        toggle("Routines tab", prefs.routinesShown, enabled = !locked) {
            prefs.routinesShown = it
            still.blocks.changed()
        }
        note(
            "Allowed apps are what still opens during a block; with the tab off, touch and hold any app to allow it. " +
                "Routines are blocks that start by themselves at set times; with the tab off, none start.",
        )
        note(DISCLAIMER)

        section("Look")
        choice("Theme", prefs.theme, Theme.entries, {
            when (it) {
                Theme.AUTO -> "Auto by time"
                Theme.SYSTEM -> "Follow phone"
                else -> name(it)
            }
        }) {
            prefs.theme = it
            recreate()
        }
        if (prefs.theme == Theme.AUTO) {
            choice("Dark from", prefs.darkFrom, Prefs.HALF_HOURS, ::clock) {
                prefs.darkFrom = it
                recreate()
            }
            choice("Light from", prefs.lightFrom, Prefs.HALF_HOURS, ::clock) {
                prefs.lightFrom = it
                recreate()
            }
        }
        if (prefs.theme == Theme.SYSTEM) {
            note("Follows the phone's dark theme, which Android can switch at sunset and sunrise (Display settings).")
        }
        choice("Accent colour", prefs.accent, Accent.entries, ::name) {
            prefs.accent = it
            recreate()
        }
        choice("Typeface", prefs.typeface, Typeface.entries, {
            when (it) {
                Typeface.GROTESK -> "Space Grotesk"
                else -> name(it)
            }
        }) {
            prefs.typeface = it
            recreate()
        }
        choice("Text size", prefs.textSize, TextSize.entries, ::name) {
            prefs.textSize = it
            recreate()
        }

        row("Plain wallpaper in the theme colour", "Set") {
            sheet.confirm(
                "Replace your wallpaper?",
                "The home screen wallpaper becomes one plain colour, the theme's. It is what shows behind " +
                    "apps while you swipe home. The lock screen is left alone.",
                yes = "Replace it", no = "Keep mine",
            ) { setPlainWallpaper() }
        }

        section("Home screen")
        row("Dock apps", "${dockApps().size}") { showDock() }
        toggle("Plain dock icons", prefs.plainIcons) { prefs.plainIcons = it }
        row("Kept out of recent apps", "${personalApps().count { prefs.leftOutOfRecents(it.key) }}") { showOffRecents() }
        note(
            "Opened from Still, these leave no card behind in recent apps. A card that is already there, or " +
                "one from a link or a notification, stays until you swipe it away once.",
        )
        choice("Figures", prefs.clockStyle, ClockStyle.entries, {
            if (it == ClockStyle.TYPE) "Typeface" else name(it)
        }) { prefs.clockStyle = it }
        toggle("Date and time line", prefs.showDate) { prefs.showDate = it }
        toggle("Battery percentage", prefs.showBattery) { prefs.showBattery = it }
        toggle("Letter rail in All apps", prefs.letterRail) { prefs.letterRail = it }
        toggle("Hide status bar", prefs.hideStatusBar) {
            prefs.hideStatusBar = it
            showStatusBar(!it)
        }

        section("Search")
        toggle("Recently used apps", prefs.recentsEnabled) {
            prefs.recentsEnabled = it
            if (!it) prefs.recents = emptyList()
        }
        toggle("App icons", prefs.searchIcons) { prefs.searchIcons = it }
        choice("Result order", prefs.resultOrder, ResultOrder.entries, {
            if (it == ResultOrder.BEST_MATCH) "Best match" else "A to Z"
        }) { prefs.resultOrder = it }
        choice("Matching", prefs.matchMode, MatchMode.entries, {
            if (it == MatchMode.ANYWHERE) "Anywhere in name" else "Start of words"
        }) { prefs.matchMode = it }
        toggle("Open keyboard automatically", prefs.autoKeyboard) { prefs.autoKeyboard = it }
        toggle("Open a single match at once", prefs.autoOpenSingle) { prefs.autoOpenSingle = it }
        note("All apps is always listed A to Z. The keyboard's Go key opens the marked result.")

        row("Hidden apps", "${prefs.hidden.size}", enabled = prefs.hidden.isNotEmpty()) { showHidden() }

        section("Stats")
        toggle("Screen time in Stats", prefs.screenTime) {
            prefs.screenTime = it
            if (!it) still.screenTime.clear() else if (!Blocks.usageAllowed(this)) Access.USAGE.request(this)
        }
        note(
            "Time in each app, read from Android's own usage records with usage access. Android keeps " +
                "them for about a week, so Still adds up each day on this phone and longer views fill in " +
                "from now on. Switching this off deletes that record.",
        )

        section("Friction")
        toggle("Slow down distracting apps", prefs.frictionOnDistracting) { prefs.frictionOnDistracting = it }
        toggle("Longer wait with each open", prefs.risingPause) { prefs.risingPause = it }
        toggle("Ask what for", prefs.askWhy) { prefs.askWhy = it }
        choice("Daily limit", prefs.dailyLimit, Friction.LIMIT_CHOICES, { if (it == 0) "Off" else "$it min" }) {
            prefs.dailyLimit = it
            if (it > 0 && !Blocks.usageAllowed(this)) Access.USAGE.request(this)
        }
        note(
            "Applies to the apps kept out of recent apps, and any you set to pause before opening, when " +
                "opened from Still. Past the daily limit the wait starts at 30 seconds. The limit needs " +
                "usage access, which then reads those apps' time in front, only when you open one. Your " +
                "answers stay on this phone, in Stats.",
        )

        section("Gestures")
        row("Swipe down", "Search", enabled = false)
        row("Touch and hold", "Menu", enabled = false)
        gesture("Double tap", prefs.doubleTap) { prefs.doubleTap = it }
        gesture("Swipe up", prefs.swipeUp) { prefs.swipeUp = it }
        gesture("Swipe left", prefs.swipeLeft) { prefs.swipeLeft = it }
        gesture("Swipe right", prefs.swipeRight) { prefs.swipeRight = it }
        note(
            "Swipe down and touch-and-hold are fixed so that search and settings can never be lost.",
        )

        section("System")
        val isDefault = DefaultHome.isDefault(this)
        row("Default launcher", if (isDefault) "Still" else "Not set") { DefaultHome.request(this) }
        row("Set up Still", "") { startActivity(Intent(this, SetupActivity::class.java)) }
        row("Back up settings", "") { pickBackupTarget() }
        row("Restore settings", if (locked) "Locked" else "", enabled = !locked) { pickBackupSource() }
        row("Reset preferences", if (locked) "Locked" else "", enabled = !locked, color = style.colors.accent) {
            sheet.confirm(
                "Reset preferences?",
                "All settings, allowed apps, routines and your tower are cleared.",
                yes = "Reset", no = "Cancel",
            ) {
                prefs.reset()
                still.screenTime.clear()
                apps.reload()
                recreate()
            }
        }
        row("About", "") {
            sheet.show(
                "About Still",
                emptyList(),
                "A launcher for choosing apps on purpose.\n\n" +
                    "No network access or analytics. Usage access shows which app opened and how long apps were used. " +
                    "Everything stays on this device.\n\n" +
                    "App icons, when shown, are drawn without colour.\n\n" +
                    "Fonts: Outfit and Space Grotesk, under the SIL Open Font License 1.1.",
            )
        }
        row("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", enabled = false)
    }

    private fun name(value: Enum<*>) = value.name.lowercase().replaceFirstChar { it.uppercase() }

    private fun header(title: String, onBack: () -> Unit) {
        // The same round back button as the tower's.
        column.addView(IconView(this, Icon.BACK, style.colors.text).apply {
            background = style.pressable(style.colors.surface, dp(22).toFloat())
            isFocusable = true
            contentDescription = "Back"
            setOnClickListener { onBack() }
        }, dp(44), dp(44))
        column.addView(style.text(title, Type.TITLE).apply {
            typeface = style.strong
            setPadding(style.inner, dp(20), style.inner, 0)
        })
    }

    private fun section(title: String) {
        group = null
        column.addView(style.label(title).apply { setPadding(style.inner, dp(28), style.inner, dp(10)) })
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
            options.add(Sheet.Option("Add an app", small = true) {
                val phone = apps.always.firstOrNull()?.key
                val others = apps.apps.filter { app -> app.key != phone && chosen.none { it.key == app.key } }
                sheet.show("Add to the dock", others.map { app -> Sheet.Option(app.label) { saveDock(chosen + app) } })
            })
        }
        val full = "The dock is full: remove one to add another.".takeIf { chosen.size >= Prefs.DOCK }
        sheet.show("Dock, left to right", options, full)
    }

    private fun showDockApp(app: AppEntry) {
        val chosen = dockApps()
        val at = chosen.indexOfFirst { it.key == app.key }
        if (at < 0) return
        fun moved(to: Int) = chosen.toMutableList().apply { add(to, removeAt(at)) }
        val options = ArrayList<Sheet.Option>()
        if (at > 0) options.add(Sheet.Option("Move left") { saveDock(moved(at - 1)) })
        if (at < chosen.lastIndex) options.add(Sheet.Option("Move right") { saveDock(moved(at + 1)) })
        options.add(Sheet.Option("Remove from the dock") { saveDock(chosen - app) })
        sheet.show(app.label, options)
    }

    private fun personalApps() = apps.apps.filter(apps::isPersonal)

    /** Every app, the chosen ones first; a touch switches one without closing the list. */
    private fun showOffRecents() {
        val sorted = personalApps().sortedBy { !prefs.leftOutOfRecents(it.key) }
        sheet.custom(
            "Kept out of recent apps",
            "Touch an app to add or remove it. A card already in recent apps stays until you swipe it away once.",
            close = "Done",
        ) { column ->
            val list = style.column().also { style.tile(it, vertical = 8) }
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
        Toast.makeText(this, if (done) "Wallpaper set" else "Could not set the wallpaper", Toast.LENGTH_SHORT).show()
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
        onClick: () -> Unit = {},
    ) {
        val name = style.text(title, Type.BODY)
        name.setTextColor(style.pressColors(if (enabled || control != null) color else style.colors.muted))
        name.isDuplicateParentStateEnabled = true
        val detail: View = control ?: style.text(value, Type.BODY, style.colors.muted).apply {
            gravity = Gravity.END
        }
        val line = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(0, dp(8), 0, dp(8))
            addView(name, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(16) })
            addView(detail, WRAP, WRAP)
            contentDescription = if (value.isEmpty()) title else "$title, $value"
        }
        if (enabled) {
            line.isFocusable = true
            line.setOnClickListener { onClick() }
        }
        (group ?: newGroup()).addView(line, MATCH, WRAP)
    }

    private fun clock(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    private fun permission(title: String, granted: Boolean, enabled: Boolean, open: () -> Unit) =
        row(title, if (granted) "Allowed" else "Tap to allow", enabled = enabled, onClick = open)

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
        control.addView(step("−", -1, "One parachute fewer"), dp(48), dp(36))
        control.addView(style.text("${prefs.parachutes().count}", Type.BODY).apply { gravity = Gravity.CENTER }, dp(48), WRAP)
        control.addView(step("+", 1, "One parachute more"), dp(48), dp(36))
        row("Parachutes", "", enabled = false, color = style.colors.text, control = control)
    }

    private fun toggle(title: String, value: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
        row(title, if (value) "On" else "Off", enabled = enabled, control = Switch(this, style.colors, value)) {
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
        sheet.show("Tap to show again", hidden.map { app ->
            Sheet.Option(app.label) {
                prefs.hidden = prefs.hidden - app.key
                rebuild()
            }
        })
    }

    private fun gesture(title: String, current: String, onChange: (String) -> Unit) {
        fun describe(action: String): String = when (action) {
            GestureAction.SEARCH -> "Search"
            GestureAction.SETTINGS -> "Settings"
            GestureAction.FOCUS -> "Go to the timer"
            GestureAction.ALL_APPS -> "All apps"
            GestureAction.NOTIFICATIONS -> "Notifications"
            GestureAction.LOCK -> "Turn screen off"
            else -> {
                val key = GestureAction.appKey(action)
                val app = key?.let { AppKey.resolveAll(listOf(it), apps.apps).firstOrNull() }
                app?.let { "Open ${it.label}" } ?: "Nothing"
            }
        }
        row(title, describe(current)) {
            val options = GestureAction.FIXED.map { action ->
                Sheet.Option(describe(action), selected = action == current) {
                    onChange(action)
                    rebuild()
                }
            } + Sheet.Option("Open an app…", selected = GestureAction.appKey(current) != null) {
                chooseApp(title) {
                    onChange(GestureAction.app(it.key))
                    rebuild()
                }
            }
            sheet.show(title, options)
        }
    }

    private fun chooseApp(title: String, onChosen: (AppEntry) -> Unit) {
        sheet.show("$title opens", apps.apps.map { app -> Sheet.Option(app.label) { onChosen(app) } })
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
            .onFailure { toast("This device has no file picker") }
    }

    @Deprecated("Framework result API; avoids an AndroidX dependency")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQUEST_BACKUP -> writeBackup(uri)
            REQUEST_RESTORE -> readBackup(uri)
        }
    }

    // File access runs off the main thread: a document provider may be slow.
    private fun writeBackup(uri: Uri) {
        val json = prefs.exportBackup()
        Thread {
            val ok = runCatching {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
            }.isSuccess
            runOnUiThread { toast(if (ok) "Settings backed up" else "Could not write the backup") }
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
                    json == null -> toast("Could not read that file")
                    prefs.session() != null -> toast("End the block before restoring")
                    else -> try {
                        prefs.importBackup(json)
                        // Lists the apps again, which fills the first bag from an older backup.
                        apps.reload()
                        toast("Settings restored")
                        recreate()
                    } catch (e: BackupException) {
                        toast(e.message ?: "Invalid backup")
                    }
                }
            }
        }.start()
    }

    private fun toast(message: String) =
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()

    companion object {
        private const val STATE_SCROLL = "scroll"
        private const val REQUEST_BACKUP = 1
        private const val REQUEST_RESTORE = 2
        private const val MAX_BACKUP_BYTES = 256 * 1024
        private const val DISCLAIMER = "With the phone lock allowed, a block returns you to Still when you " +
            "open anything not allowed; Still has to be your home app for that. Calls, alarms and keyboards " +
            "always work. Notifications from other " +
            "apps are put away until the block ends. It does not use accessibility, which some payment " +
            "apps refuse to run beside."
    }
}
