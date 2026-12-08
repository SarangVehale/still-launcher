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
import android.os.Parcelable
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout

/** Android widgets on the home tab. Each is stored as its id, with a "+" when it is the larger one. */
class Widgets(private val activity: HomeActivity) {
    class Placed(val id: Int, val large: Boolean, val info: AppWidgetProviderInfo)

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
                        @Suppress("DEPRECATION")
                        v.post { updateAppWidgetSize(Bundle(), width, height, width, height) }
                    }
                }
            }
        }
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    fun add() {
        pending = host.allocateAppWidgetId()
        val pick = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
            // Android's picker expects both lists, even when empty.
            .putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_INFO, ArrayList<Parcelable>())
            .putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_EXTRAS, ArrayList<Parcelable>())
        @Suppress("DEPRECATION")
        runCatching { activity.startActivityForResult(pick, PICK) }.onFailure {
            host.deleteAppWidgetId(pending)
            activity.toast("This phone has no widget picker")
        }
    }

    fun result(request: Int, result: Int, data: Intent?) {
        if (request != PICK && request != CONFIGURE) return
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending) ?: pending
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val info = manager.getAppWidgetInfo(id)
        if (result != Activity.RESULT_OK || info == null) {
            host.deleteAppWidgetId(id)
            return
        }
        val optional = Build.VERSION.SDK_INT >= 28 &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (request == PICK && info.configure != null && !optional) {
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
        private const val PICK = 41
        private const val CONFIGURE = 42
        private const val PENDING = "pending_widget"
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
