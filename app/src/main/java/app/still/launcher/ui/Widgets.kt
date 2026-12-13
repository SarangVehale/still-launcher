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
import android.util.SizeF
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout

/** Android widgets on the home tab. Each is stored as its id, with a "+" when it is the larger one. */
class Widgets(private val activity: HomeActivity) {
    class Placed(val id: Int, val large: Boolean, val info: AppWidgetProviderInfo)
    class App(val packageName: String, val label: String, val widgets: List<Pair<AppWidgetProviderInfo, String>>)

    private val manager = AppWidgetManager.getInstance(activity)
    private val host = AppWidgetHost(activity.applicationContext, HOST)
    private val views = HashMap<Int, AppWidgetHostView>()
    private var pending = AppWidgetManager.INVALID_APPWIDGET_ID

    private val prefs get() = activity.prefs

    /** Widgets whose app is still installed. */
    fun placed(): List<Placed> = prefs.widgets.mapNotNull { entry ->
        val id = entry.removeSuffix("+").toIntOrNull() ?: return@mapNotNull null
        manager.getAppWidgetInfo(id)?.let { Placed(id, entry.endsWith("+"), it) }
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
        val kept = placed().map { it.id }.toSet()
        runCatching { host.appWidgetIds.filter { it !in kept }.forEach(host::deleteAppWidgetId) }
    }

    /** The widget's view, free to be added to a new parent. */
    fun view(widget: Placed): AppWidgetHostView {
        val view = views.getOrPut(widget.id) {
            host.createView(activity, widget.id, widget.info).apply {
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

    /** Every home-screen widget the phone's apps offer, the everyday work apps first. */
    fun choices(): List<App> {
        val distracting = activity.apps.apps
            .filter { activity.prefs.leftOutOfRecents(it.key) }.mapTo(mutableSetOf()) { it.packageName }
        val users = activity.getSystemService(UserManager::class.java)
        return users.userProfiles.flatMap { user ->
            runCatching { manager.getInstalledProvidersForProfile(user) }.getOrDefault(emptyList())
        }
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            // A widget would put an app you are slowing down straight back on the home screen.
            .filter { it.provider.packageName !in distracting && it.provider.packageName != activity.packageName }
            .groupBy { it.provider.packageName to it.profile }
            .map { (key, providers) ->
                val name = activity.packageManager.run {
                    runCatching { getApplicationLabel(getApplicationInfo(key.first, 0)).toString() }
                        .getOrDefault(key.first)
                }
                val label = if (key.second == Process.myUserHandle()) name else "$name (work)"
                App(key.first, label, providers.map { it to it.loadLabel(activity.packageManager) })
            }
            .sortedWith(compareBy<App> { rank(it.packageName) }.thenBy { it.label.lowercase() })
    }

    private fun rank(packageName: String) = FIRST.indexOf(packageName).let { if (it < 0) FIRST.size else it }

    /** Android asks once whether Still may show widgets; after that they are added directly. */
    fun add(info: AppWidgetProviderInfo) {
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
        prefs.widgets = (placed().map(::encode) + "$id").distinct()
        activity.render()
    }

    private fun encode(widget: Placed) = if (widget.large) "${widget.id}+" else "${widget.id}"

    fun resize(id: Int) {
        prefs.widgets = placed().map { if (it.id == id) encode(Placed(id, !it.large, it.info)) else encode(it) }
        activity.render()
    }

    fun moveUp(id: Int) {
        val list = placed().map(::encode).toMutableList()
        val at = list.indexOfFirst { it.removeSuffix("+") == "$id" }
        if (at > 0) list.add(at - 1, list.removeAt(at))
        prefs.widgets = list
        activity.render()
    }

    fun remove(id: Int) {
        prefs.widgets = placed().filter { it.id != id }.map(::encode)
        views.remove(id)
        host.deleteAppWidgetId(id)
        activity.render()
    }

    fun save(state: Bundle) = state.putInt(PENDING, pending)

    fun restore(state: Bundle) {
        pending = state.getInt(PENDING, AppWidgetManager.INVALID_APPWIDGET_ID)
    }

    companion object {
        const val MAX = 3
        private const val HOST = 1
        private const val BIND = 43
        private const val CONFIGURE = 42
        private const val PENDING = "pending_widget"

        /** Listed first: mail, calendars, tasks, notes and work chat. */
        private val FIRST = listOf(
            "com.google.android.gm", "com.microsoft.office.outlook", "ch.protonmail.android",
            "com.yahoo.mobile.client.android.mail",
            "com.google.android.calendar", "com.cron.calendar", "com.samsung.android.calendar",
            "me.proton.android.calendar",
            "com.todoist", "com.google.android.apps.tasks", "com.microsoft.todos", "com.ticktick.task", "com.anydo",
            "com.google.android.keep", "notion.id", "com.Slack", "com.microsoft.teams",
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
