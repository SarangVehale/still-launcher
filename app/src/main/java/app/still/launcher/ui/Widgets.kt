package app.still.launcher.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserManager
import android.graphics.Color
import android.util.SizeF
import android.util.SparseIntArray
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * A widget from a work app, standing where the calendar card does: one or the other. Its id is
 * what is stored.
 */
class Widgets(private val activity: HomeActivity) {
    class Placed(val id: Int, val info: AppWidgetProviderInfo)
    class App(val packageName: String, val label: String, val widgets: List<Pair<AppWidgetProviderInfo, String>>)

    private val manager = AppWidgetManager.getInstance(activity)
    private val host = AppWidgetHost(activity.applicationContext, HOST)
    private val views = HashMap<Int, AppWidgetHostView>()
    private var pending = AppWidgetManager.INVALID_APPWIDGET_ID

    private val prefs get() = activity.prefs

    /** The widget on show, if its app is still installed; null means the calendar. */
    fun current(): Placed? = prefs.widgets.firstNotNullOfOrNull { entry ->
        // Older versions marked a larger widget with "+".
        val id = entry.removeSuffix("+").toIntOrNull() ?: return@firstNotNullOfOrNull null
        manager.getAppWidgetInfo(id)?.takeIf { it.provider.packageName in WORK }?.let { Placed(id, it) }
    }

    /** Updates arrive only while the home screen is on show. */
    fun start() {
        runCatching { host.startListening() }
    }

    fun stop() {
        runCatching { host.stopListening() }
    }

    /** Releases ids left behind by a reset or a restored backup. */
    fun prune() {
        val kept = setOfNotNull(current()?.id)
        runCatching { host.appWidgetIds.filter { it !in kept }.forEach(host::deleteAppWidgetId) }
    }

    /**
     * A widget that takes its colours from Android's Material You palette is drawn in Still's: its
     * light or dark side follows Still's theme, and its tones are blended from the theme's colours.
     * A widget with colours of its own is left as its app drew it; no launcher can change those.
     */
    private fun themed(): Context {
        if (Build.VERSION.SDK_INT < 31) return activity
        val config = android.content.res.Configuration(activity.resources.configuration)
        val night = if (activity.style.colors.light) android.content.res.Configuration.UI_MODE_NIGHT_NO
        else android.content.res.Configuration.UI_MODE_NIGHT_YES
        config.uiMode = (config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return activity.createConfigurationContext(config)
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    private fun palette(): SparseIntArray {
        val colors = activity.style.colors
        // Tone 0 is the lightest. In a light theme that is the page; in a dark one, the text.
        val lightEnd = if (colors.light) colors.background else colors.text
        val darkEnd = if (colors.light) colors.text else colors.background
        fun blend(from: Int, to: Int, at: Float) = Color.rgb(
            (Color.red(from) + (Color.red(to) - Color.red(from)) * at).toInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * at).toInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * at).toInt(),
        )
        val map = SparseIntArray()
        for (field in android.R.color::class.java.fields) {
            val match = Regex("system_(accent[123]|neutral[12])_(\\d+)").matchEntire(field.name) ?: continue
            val (family, tone) = match.destructured
            val at = tone.toInt() / 1000f
            val color = when {
                family.startsWith("accent") && tone.toInt() in 400..600 -> colors.accent
                family.startsWith("neutral") && tone.toInt() == 50 -> colors.surface
                else -> blend(lightEnd, darkEnd, at)
            }
            map.put(field.getInt(null), color)
        }
        return map
    }

    /** The widget's view, free to be added to a new parent. */
    fun view(widget: Placed): AppWidgetHostView {
        val view = views.getOrPut(widget.id) {
            host.createView(themed(), widget.id, widget.info).apply {
                if (Build.VERSION.SDK_INT >= 31) runCatching { setColorResources(palette()) }
                // Told only of a new size: each report makes the widget draw again.
                var told = 0 to 0
                // The card around it already gives the margin; Android's own would double it.
                setPadding(0, 0, 0, 0)
                addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                    val density = v.resources.displayMetrics.density
                    val width = ((right - left) / density).toInt()
                    val height = ((bottom - top) / density).toInt()
                    if (width > 0 && height > 0 && told != width to height) {
                        told = width to height
                        v.post {
                            if (Build.VERSION.SDK_INT >= 31) {
                                updateAppWidgetSize(Bundle(), listOf(SizeF(width.toFloat(), height.toFloat())))
                            } else {
                                @Suppress("DEPRECATION")
                                updateAppWidgetSize(Bundle(), width, height, width, height)
                            }
                        }
                    }
                }
            }
        }
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    /** The home-screen widgets of the work apps on this phone. */
    fun choices(): List<App> {
        val distracting = activity.apps.apps
            .filter { activity.prefs.leftOutOfRecents(it.key) }.mapTo(mutableSetOf()) { it.packageName }
        val users = activity.getSystemService(UserManager::class.java)
        return users.userProfiles.flatMap { user ->
            runCatching { manager.getInstalledProvidersForProfile(user) }.getOrDefault(emptyList())
        }
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            // Only what you work with, and never an app you are slowing down.
            .filter { it.provider.packageName in WORK && it.provider.packageName !in distracting }
            .groupBy { it.provider.packageName to it.profile }
            .map { (key, providers) ->
                val name = activity.packageManager.run {
                    runCatching { getApplicationLabel(getApplicationInfo(key.first, 0)).toString() }
                        .getOrDefault(key.first)
                }
                val label = if (key.second == Process.myUserHandle()) name else "$name (work)"
                App(key.first, label, providers.map { it to it.loadLabel(activity.packageManager) })
            }
            .sortedBy { WORK.indexOf(it.packageName) }
    }

    /** Android asks once whether Still may show widgets; after that they are added directly. */
    fun add(info: AppWidgetProviderInfo) {
        activity.sheet.confirm(
            "Show this widget?",
            "A widget is a small window of another app. Still would like to show ${info.loadLabel(activity.packageManager)} " +
                "on the home screen, in Still's colours where the app allows it.\n\n" +
                "Android may ask you to allow it. The widget is run by its own app; Still only gives it a place to sit.",
            yes = "Continue", no = "Not now",
        ) { bind(info) }
    }

    private fun bind(info: AppWidgetProviderInfo) {
        pending = host.allocateAppWidgetId()
        if (runCatching { manager.bindAppWidgetIdIfAllowed(pending, info.profile, info.provider, null) }.getOrDefault(false)) {
            configure(pending)
            return
        }
        val ask = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        @Suppress("DEPRECATION")
        runCatching { activity.startActivityForResult(ask, BIND) }.onFailure {
            host.deleteAppWidgetId(pending)
            activity.toast("This phone does not let launchers add widgets")
        }
    }

    fun result(request: Int, result: Int, data: Intent?) {
        if (request != BIND && request != CONFIGURE) return
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending) ?: pending
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        if (result != Activity.RESULT_OK || manager.getAppWidgetInfo(id) == null) {
            host.deleteAppWidgetId(id)
            return
        }
        if (request == BIND) configure(id) else keep(id)
    }

    /** Opens the widget's own settings first, if it cannot do without them. */
    private fun configure(id: Int) {
        val info = manager.getAppWidgetInfo(id) ?: return
        val optional = Build.VERSION.SDK_INT >= 28 &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure != null && !optional) {
            pending = id
            runCatching { host.startAppWidgetConfigureActivityForResult(activity, id, 0, CONFIGURE, null) }
                .onFailure { keep(id) }
        } else {
            keep(id)
        }
    }

    private fun keep(id: Int) {
        forget()
        prefs.widgets = listOf("$id")
        activity.render()
    }

    /** Back to the calendar. */
    fun remove() {
        forget()
        activity.render()
    }

    private fun forget() {
        for (entry in prefs.widgets) entry.removeSuffix("+").toIntOrNull()?.let {
            views.remove(it)
            host.deleteAppWidgetId(it)
        }
        prefs.widgets = emptyList()
    }

    fun save(state: Bundle) = state.putInt(PENDING, pending)

    fun restore(state: Bundle) {
        pending = state.getInt(PENDING, AppWidgetManager.INVALID_APPWIDGET_ID)
    }

    companion object {
        private const val HOST = 1
        private const val BIND = 43
        private const val CONFIGURE = 42
        private const val PENDING = "pending_widget"

        /** Mail, calendars, tasks, notes, work chat and meetings, in the order they are listed. */
        private val WORK = listOf(
            "com.google.android.gm", "com.microsoft.office.outlook", "ch.protonmail.android",
            "com.yahoo.mobile.client.android.mail", "net.thunderbird.android", "com.readdle.spark", "com.fsck.k9",
            "com.google.android.calendar", "com.cron.calendar", "com.samsung.android.calendar",
            "me.proton.android.calendar", "org.fossify.calendar", "com.android.calendar",
            "com.todoist", "com.google.android.apps.tasks", "com.microsoft.todos", "com.ticktick.task", "com.anydo",
            "com.asana.app", "com.trello", "co.mangotechnologies.clickup", "com.monday.monday", "app.linear",
            "com.atlassian.android.jira.core",
            "com.google.android.keep", "notion.id", "md.obsidian", "com.microsoft.office.onenote", "com.evernote",
            "com.google.android.apps.docs", "com.github.android",
            "com.Slack", "com.microsoft.teams", "com.google.android.apps.dynamite", "us.zoom.videomeetings",
        )
    }
}

/** Leaves touches on a widget to the widget, so that its own list can scroll. */
@SuppressLint("ViewConstructor")
class WidgetFrame(context: Context) : FrameLayout(context) {
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent.requestDisallowInterceptTouchEvent(true)
        return false
    }
}
