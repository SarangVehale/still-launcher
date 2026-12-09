package app.still.launcher.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import app.still.launcher.core.Friction
import java.time.LocalDate
import java.time.ZoneId

/**
 * Minutes an app has been in front since midnight, from Android's usage events. Needs usage
 * access, and is read only when an app that has a daily limit is about to open.
 */
object UsageToday {
    fun minutes(context: Context, packageName: String): Int {
        val now = System.currentTimeMillis()
        val from = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val events = runCatching {
            context.getSystemService(UsageStatsManager::class.java).queryEvents(from, now)
        }.getOrNull() ?: return 0
        val seen = mutableListOf<Friction.Event>()
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            if (event.packageName != packageName) continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> seen += Friction.Event(event.timeStamp, Friction.Edge.START, packageName)
                UsageEvents.Event.ACTIVITY_PAUSED -> seen += Friction.Event(event.timeStamp, Friction.Edge.STOP, packageName)
            }
        }
        return (Friction.foreground(seen, packageName, from, now) / 60_000).toInt()
    }
}
