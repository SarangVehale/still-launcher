package app.still.launcher.block

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import app.still.launcher.StillApp
import app.still.launcher.core.Passes
import app.still.launcher.ui.GateActivity

/**
 * Makes the wait hold however an app is reached: a link, a notification or the recent apps. While
 * the screen is on and no block is running, it notes which app is in front; one with a wait that
 * Still did not open is answered by asking over it. Android keeps the home app's process
 * alive, so this needs no service of its own, and none is started.
 */
class Watch(private val app: StillApp) {
    private val handler = Handler(Looper.getMainLooper())
    private val passes = Passes()
    private var since = 0L
    /** The newest event taken in: looking back a little must not take one in twice. */
    private var latest = 0L
    private var primed = false

    private val poll = object : Runnable {
        override fun run() {
            handler.removeCallbacks(this)
            if (!wanted()) {
                // Whatever happens meanwhile is not looked back on.
                primed = false
                return
            }
            read()
            handler.postDelayed(this, POLL_MS)
        }
    }

    fun start() {
        val screen = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!app.blocks.homeInFront) poll.run()
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
        filter.addAction(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(screen, filter)
        }
        poll.run()
    }

    /** Still opened this app itself, after its wait if it has one. */
    fun opened(packageName: String) = passes.grant(packageName, System.currentTimeMillis())

    /**
     * The home screen is showing: the next visit to any app starts afresh. Nothing can be slipping
     * past while it is in front, so it does not look until [away], which keeps scrolling smooth.
     */
    fun home() {
        passes.clear()
        val now = System.currentTimeMillis()
        passes.arrive(app.packageName, now)
        since = now
        latest = now
        primed = true
        handler.removeCallbacks(poll)
    }

    /** The home screen is no longer in front. What has happened since [home] is looked at. */
    fun away() {
        handler.removeCallbacks(poll)
        handler.postDelayed(poll, POLL_MS)
    }

    private fun wanted() = app.prefs.recentsGate &&
        app.getSystemService(PowerManager::class.java).isInteractive &&
        app.prefs.session()?.isOpen(System.currentTimeMillis()) != false &&
        Blocks.usageAllowed(app)

    private fun read() {
        val now = System.currentTimeMillis()
        if (!primed) since = now - FIRST_LOOK_MS
        val events = app.getSystemService(UsageStatsManager::class.java).queryEvents(since, now) ?: return
        val event = UsageEvents.Event()
        var arrived = ""
        while (events.getNextEvent(event)) {
            // The same value as ACTIVITY_RESUMED, under the name it had before Android 10.
            @Suppress("DEPRECATION")
            if (event.eventType != UsageEvents.Event.MOVE_TO_FOREGROUND) continue
            if (event.timeStamp <= latest) continue
            latest = event.timeStamp
            if (event.packageName == passes.front) continue
            arrived = if (passes.arrive(event.packageName, event.timeStamp)) "" else event.packageName
        }
        // Events can be written a moment late, so look back a little next time.
        since = now - OVERLAP_MS
        // The first look only learns where things stand.
        if (!primed) {
            primed = true
            return
        }
        if (arrived.isNotEmpty() && arrived != app.packageName) ask(arrived)
    }

    private fun ask(packageName: String) {
        if (!app.apps.loaded) return
        val entry = app.apps.apps.firstOrNull {
            it.packageName == packageName && app.apps.isPersonal(it) && app.prefs.hasFriction(it.key)
        } ?: return
        // Never pull someone out of a call, and leave the lock screen alone.
        if (app.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return
        if (app.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        // Android lets the default home app start a screen from behind.
        val gate = Intent(app, GateActivity::class.java)
            .putExtra(GateActivity.EXTRA_APP, entry.key)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { app.startActivity(gate) }
    }

    private companion object {
        const val POLL_MS = 700L
        const val OVERLAP_MS = 1_000L
        const val FIRST_LOOK_MS = 10 * 60_000L
    }
}
