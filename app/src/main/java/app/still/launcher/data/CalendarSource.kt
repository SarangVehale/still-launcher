package app.still.launcher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import app.still.launcher.R
import app.still.launcher.core.Agenda
import app.still.launcher.core.Event
import app.still.launcher.str
import java.util.concurrent.Executors

/**
 * The coming week from the calendars synced to this phone, whichever account they belong to.
 * Read off the main thread, and watched only while the home screen is on show.
 */
class CalendarSource(private val context: Context, private val onChange: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "calendar") }
    private var watching = false

    /** Replaced, never mutated. Null until the first read. */
    var events: List<Event>? = null
        private set

    val allowed
        get() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = load()
    }

    fun start() {
        if (!allowed) return
        if (!watching) {
            context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
            watching = true
        }
        load()
    }

    fun stop() {
        if (!watching) return
        context.contentResolver.unregisterContentObserver(observer)
        watching = false
    }

    private fun load() {
        worker.execute {
            val read = runCatching(::read).getOrNull() ?: return@execute
            main.post {
                if (read != events) {
                    events = read
                    onChange()
                }
            }
        }
    }

    private fun read(): List<Event> {
        val now = System.currentTimeMillis()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            // From a day back, so that today's all-day events (UTC midnights) are included.
            ContentUris.appendId(it, now - DAY)
            ContentUris.appendId(it, now + DAYS * DAY)
        }.build()
        val columns = arrayOf(
            Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
            Instances.EVENT_LOCATION, Instances.DESCRIPTION,
        )
        val shown = "${Instances.VISIBLE} = 1 AND ${Instances.SELF_ATTENDEE_STATUS} != " +
            "${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}"
        val events = ArrayList<Event>()
        context.contentResolver.query(uri, columns, shown, null, "${Instances.BEGIN} ASC")?.use {
            while (it.moveToNext() && events.size < MAX) {
                events.add(
                    Event(
                        id = it.getLong(0),
                        title = it.getString(1).orEmpty().ifBlank { str(R.string.no_title) },
                        begin = it.getLong(2),
                        end = it.getLong(3),
                        allDay = it.getInt(4) != 0,
                        link = Agenda.meetingLink(it.getString(5), it.getString(6)),
                    ),
                )
            }
        }
        return events
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
        const val DAYS = 7
        const val MAX = 100
    }
}
