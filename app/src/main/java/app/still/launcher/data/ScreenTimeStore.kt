package app.still.launcher.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import app.still.launcher.block.Blocks
import app.still.launcher.core.ScreenTime
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors

/**
 * Screen time for the Stats tab, from the same usage records Android's own screen-time page
 * reads. Kept in a file of its own, on this phone only, and not part of a backup.
 */
class ScreenTimeStore(private val context: Context) {
    private val store by lazy { context.getSharedPreferences("screen_time", Context.MODE_PRIVATE) }
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var cached: Map<LocalDate, ScreenTime.Day>? = null
    private var read = 0L
    private var reading = false

    val allowed get() = Blocks.usageAllowed(context)

    fun days(): Map<LocalDate, ScreenTime.Day> = cached ?: store.all.values
        .mapNotNull { (it as? String)?.let(ScreenTime::decode) }.toMap().also { cached = it }

    /**
     * Reads Android's records again, off the main thread, unless that was done in the last
     * [age] milliseconds. [done] runs on the main thread, and only if something was read.
     */
    fun refresh(age: Long = MINUTE, done: () -> Unit = {}) {
        val now = System.currentTimeMillis()
        if (reading || now - read < age || !allowed) return
        reading = true
        val kept = days()
        worker.execute {
            val merged = runCatching { ScreenTime.merge(kept, query(now)) }.getOrNull()
            main.post {
                reading = false
                // Cleared while we were reading: leave it cleared.
                if (merged == null || cached !== kept) return@post
                read = now
                cached = merged
                val editor = store.edit().clear()
                for ((date, day) in merged) editor.putString(date.toString(), ScreenTime.encode(date, day))
                editor.apply()
                done()
            }
        }
    }

    fun clear() {
        store.edit().clear().apply()
        cached = null
        read = 0
    }

    private fun query(now: Long): Map<LocalDate, ScreenTime.Day> {
        val zone = ZoneId.systemDefault()
        val from = LocalDate.now(zone).minusDays(LOOK_BACK).atStartOfDay(zone).toInstant().toEpochMilli()
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, now)
            ?: return emptyMap()
        val seen = mutableListOf<ScreenTime.Event>()
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> ScreenTime.Kind.RESUME
                UsageEvents.Event.ACTIVITY_PAUSED, STOPPED -> ScreenTime.Kind.PAUSE
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, SHUTDOWN -> ScreenTime.Kind.OFF
                UsageEvents.Event.SCREEN_INTERACTIVE, STARTUP -> ScreenTime.Kind.ON
                else -> continue
            }
            seen += ScreenTime.Event(event.timeStamp, kind, event.packageName.orEmpty(), event.className.orEmpty())
        }
        return ScreenTime.days(seen, from, now, zone, notApps())
    }

    /**
     * Time on a home screen (the phone's own serves recent apps) or in the system's panels is not
     * time in an app. Something that can also be opened from an app list, as Settings can, stays.
     */
    private fun notApps(): Set<String> {
        fun packages(category: String) = context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }
        return packages(Intent.CATEGORY_HOME) - packages(Intent.CATEGORY_LAUNCHER) +
            context.packageName + "com.android.systemui"
    }

    private companion object {
        const val MINUTE = 60_000L
        const val LOOK_BACK = 10L

        // ACTIVITY_STOPPED, DEVICE_SHUTDOWN and DEVICE_STARTUP, named only from Android 10.
        const val STOPPED = 23
        const val SHUTDOWN = 26
        const val STARTUP = 27
    }
}
