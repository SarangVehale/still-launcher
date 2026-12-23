package app.still.launcher.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.window.OnBackInvokedDispatcher
import app.still.launcher.Packs
import app.still.launcher.R
import app.still.launcher.StillApp
import app.still.launcher.block.Blocks
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.Friction
import app.still.launcher.data.UsageToday
import app.still.launcher.plural
import app.still.launcher.str

/** Window set-up shared by both screens: edge to edge, insets and back handling. */
abstract class BaseActivity : Activity() {
    protected val still get() = application as StillApp
    val prefs get() = still.prefs
    val screenTimes get() = still.screenTime
    val apps get() = still.apps

    lateinit var style: Style
        private set
    lateinit var root: FrameLayout
        private set
    lateinit var sheet: Sheet
        private set

    /** The switch in Android's settings that was just opened, until the screen is back in front. */
    var awaitingSwitch: Access? = null

    /** The language the words were drawn in, so that a language added elsewhere redraws this screen. */
    private var wordsStamp = Packs.stamp

    override fun onResume() {
        super.onResume()
        if (wordsStamp != Packs.stamp) {
            wordsStamp = Packs.stamp
            recreate()
            return
        }
        val asked = awaitingSwitch ?: return
        awaitingSwitch = null
        // Posted, so that it comes after whatever the screen redraws as it comes back.
        if (!asked.granted(this) && asked.mayBeRestricted(this)) root.post { asked.explainRestricted(this) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        style = Style(this, prefs)
        Haptics.enabled = prefs.haptics
        val colors = style.colors
        root = FrameLayout(this).apply { setBackgroundColor(colors.background) }
        window.setBackgroundDrawable(ColorDrawable(colors.background))
        sheet = Sheet(style, root, root)
        setContentView(root)
        handleInsets()
        matchSystemBars()
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                back()
            }
        }
    }

    /**
     * From Android 11 the app draws behind the system bars and pads for them and the
     * keyboard itself. Older versions keep opaque black bars and adjustResize, which looks
     * the same.
     */
    private fun handleInsets() {
        // What shows before the first frame, and behind the app while it is being redrawn.
        window.setBackgroundDrawable(ColorDrawable(style.colors.background))
        if (Build.VERSION.SDK_INT >= 33) {
            splashScreen.setSplashScreenTheme(if (style.colors.light) R.style.Theme_Still else R.style.Theme_Still_Dark)
        }
        if (Build.VERSION.SDK_INT < 30) return
        window.setDecorFitsSystemWindows(false)
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        root.setOnApplyWindowInsetsListener { view, insets ->
            val safe = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
            )
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            WindowInsets.CONSUMED
        }
    }

    /** Dark bar icons on the light theme, and bars the colour of the screen before Android 11. */
    @Suppress("DEPRECATION")
    private fun matchSystemBars() {
        val colors = style.colors
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (colors.light) light else 0, light)
        } else {
            window.statusBarColor = colors.background
            window.navigationBarColor = colors.background
            window.decorView.systemUiVisibility = lightBarFlags()
        }
    }

    @Suppress("DEPRECATION")
    private fun lightBarFlags() = if (style.colors.light) {
        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    } else {
        0
    }

    // Only reached below Android 13; newer versions use the callback registered in onCreate.
    @Deprecated("Needed below Android 13")
    @SuppressLint("GestureBackNavigation")
    @Suppress("DEPRECATION", "MissingSuperCall")
    override fun onBackPressed() = back()

    private fun back() {
        if (!sheet.dismiss()) onBack()
    }

    /**
     * Runs [open] at once, or after the step an app that leads you astray gets: a wait that
     * grows with each open and with time over the daily limit, and a line on what for.
     * Only opens from Still pass through here; one from a link or a notification does not.
     */
    protected fun afterPause(app: AppEntry, onLeave: (() -> Unit)? = null, open: () -> Unit) {
        if (!prefs.hasFriction(app.key)) return open()
        val opens = prefs.opensToday(app.key)
        val limit = prefs.dailyLimit
        val used = if (limit > 0 && Blocks.usageAllowed(this)) UsageToday.minutes(this, AppKey.packageOf(app.key)) else null
        val over = used != null && used >= limit
        val lines = buildList {
            if (opens > 0) add(plural(R.plurals.opened_today, opens, opens))
            if (used != null) add(str(R.string.min_used_today, used, limit))
            add(if (over) str(R.string.you_are_over_your_limit_is) else str(R.string.is_this_what_you_picked_up))
        }
        sheet.gate(
            str(R.string.open_app_question, app.label), lines.joinToString("\n"),
            Friction.delay(opens, prefs.risingPause, over), prefs.askWhy, onLeave,
        ) { reason ->
            prefs.countOpen(app.key)
            if (reason.isNotEmpty()) prefs.addReason(app.key, reason)
            open()
        }
    }

    /** Back with no sheet open. */
    protected abstract fun onBack()


    /** A hidden bar comes back for a moment with a swipe from its edge. */
    @Suppress("DEPRECATION")
    protected fun showBars(status: Boolean, navigation: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val controller = window.insetsController ?: return
            controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            fun set(type: Int, visible: Boolean) = if (visible) controller.show(type) else controller.hide(type)
            set(WindowInsets.Type.statusBars(), status)
            set(WindowInsets.Type.navigationBars(), navigation)
        } else {
            var flags = lightBarFlags()
            if (!status) flags = flags or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            if (!navigation) flags = flags or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            window.decorView.systemUiVisibility = flags
        }
    }
}
