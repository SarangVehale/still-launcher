package app.still.launcher.block

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import app.still.launcher.R
import app.still.launcher.StillApp
import app.still.launcher.str
import app.still.launcher.ui.HomeActivity

/**
 * The phone lock, running only while a block or Pomodoro is on. It asks Android which app
 * came to the front and has [Blocks] send anything not allowed home. It is not an
 * accessibility service, which payment apps refuse to run beside, and nothing drawn over apps.
 */
class LockService : Service() {
    private val blocks get() = (application as StillApp).blocks
    private val handler = Handler(Looper.getMainLooper())
    private var since = 0L
    private var front = ""
    private var activity = ""

    private val poll = object : Runnable {
        override fun run() {
            handler.removeCallbacks(this)
            // Nothing can be opened while the screen is off; waking restarts this.
            if (!getSystemService(PowerManager::class.java).isInteractive) return
            val arrived = read()
            if (front.isNotEmpty()) blocks.front(front, activity, arrived)
            handler.postDelayed(this, POLL_MS)
        }
    }

    /** Takes in the events since the last look; true if another app came to the front. */
    private fun read(): Boolean {
        val now = System.currentTimeMillis()
        val events = getSystemService(UsageStatsManager::class.java).queryEvents(since, now) ?: return false
        val event = UsageEvents.Event()
        val was = front
        while (events.getNextEvent(event)) {
            // The same value as ACTIVITY_RESUMED, under the name it had before Android 10.
            @Suppress("DEPRECATION")
            if (event.eventType != UsageEvents.Event.MOVE_TO_FOREGROUND) continue
            front = event.packageName
            activity = event.className.orEmpty()
        }
        // Events can be written a moment late, so look back a little next time.
        since = now - OVERLAP_MS
        return was.isNotEmpty() && front != was
    }

    private val wake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            blocks.sync()
            poll.run()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
        filter.addAction(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(wake, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(wake, filter)
        }
        since = System.currentTimeMillis() - FIRST_LOOK_MS
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, notification())
        }
        // Restarted by Android after being killed: bring the rest of the block back too.
        if (intent == null) blocks.sync()
        poll.run()
        return START_STICKY
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, str(R.string.block_running), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_foreground)
            .setContentTitle(str(R.string.block_running))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        unregisterReceiver(wake)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "block"
        private const val ID = 1
        private const val POLL_MS = 400L
        private const val OVERLAP_MS = 1000L
        private const val FIRST_LOOK_MS = 60 * 60_000L
        fun start(context: Context) {
            // Android may refuse a start from the background; the next visit home retries.
            runCatching { context.startForegroundService(Intent(context, LockService::class.java)) }
        }

        fun stop(context: Context) {
            // Harmless when it is not running, including one Android restarted by itself.
            context.stopService(Intent(context, LockService::class.java))
        }
    }
}
