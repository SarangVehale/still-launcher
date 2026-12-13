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
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.FrameLayout
import kotlin.math.abs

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

/**
 * Leaves touches on a widget to the widget, so that its own list can scroll, but keeps a double
 * tap for Still: while that is in use, a tap is passed on only once no second has followed.
 */
@SuppressLint("ViewConstructor")
class WidgetFrame(
    context: Context,
    private val doubleTapUsed: () -> Boolean,
    private val onDoubleTap: () -> Unit,
) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var waiting: Runnable? = null
    private var second = false
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                downX = event.x
                downY = event.y
                moved = false
                second = waiting != null
                waiting?.let(::removeCallbacks)
                waiting = null
                return second
            }
            MotionEvent.ACTION_MOVE ->
                if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) moved = true
            // Keeping the lift from the widget cancels its own tap, which is replayed after the wait.
            MotionEvent.ACTION_UP -> return lifted(event, tapAt(this, event.x, event.y))
        }
        return false
    }

    /** A second tap, or a tap on a part of the widget that does nothing. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE ->
                if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) moved = true
            MotionEvent.ACTION_UP -> if (second) {
                second = false
                onDoubleTap()
            } else {
                lifted(event, null)
            }
        }
        return true
    }

    /** Waits to see whether a second tap follows; true if this one is being held back. */
    private fun lifted(event: MotionEvent, tap: (() -> Unit)?): Boolean {
        val quick = event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
        if (!doubleTapUsed() || moved || !quick) return false
        val run = Runnable {
            waiting = null
            tap?.invoke()
        }
        waiting = run
        postDelayed(run, ViewConfiguration.getDoubleTapTimeout().toLong())
        return true
    }

    /** What a tap at this point of [group] would have done: a button, or a row of a list. */
    private fun tapAt(group: ViewGroup, x: Float, y: Float): (() -> Unit)? {
        for (i in group.childCount - 1 downTo 0) {
            val child = group.getChildAt(i)
            val left = x + group.scrollX - child.left
            val top = y + group.scrollY - child.top
            if (child.visibility != View.VISIBLE || left < 0 || top < 0 || left >= child.width || top >= child.height) {
                continue
            }
            if (child is ViewGroup) tapAt(child, left, top)?.let { return it }
            if (child.hasOnClickListeners()) return { child.performClick() }
            if (group is AdapterView<*>) {
                val position = group.getPositionForView(child)
                return { group.performItemClick(child, position, group.getItemIdAtPosition(position)) }
            }
        }
        return null
    }
}
