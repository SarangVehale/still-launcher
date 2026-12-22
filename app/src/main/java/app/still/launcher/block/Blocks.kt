package app.still.launcher.block

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.NotificationManager.Policy
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import app.still.launcher.StillApp
import app.still.launcher.core.AppKey
import app.still.launcher.core.ConfirmIdentity
import app.still.launcher.core.DefaultApps
import app.still.launcher.core.FocusSession
import app.still.launcher.core.Sound
import app.still.launcher.core.Tally
import app.still.launcher.ui.DefaultHome

/**
 * Everything a block does to the phone: the lock, notifications and the sound. [sync] brings
 * all three in line with the stored session, and is safe to call at any time.
 */
class Blocks(private val app: StillApp) {
    private val prefs get() = app.prefs
    private val main = Handler(Looper.getMainLooper())
    private val noise = lazy { NoisePlayer(app) }
    private var guard: NotificationGuard? = null
    private var locked = false
    private var allowed: Set<String> = emptySet()
    private var bouncedAt = 0L
    /** The blocked app now in front, since when, and whether its visit is still to be counted. */
    private var visitor = ""
    private var visitorSince = 0L
    private var uncounted = false
    /** Apps with a call notification up, by its key: they may show their call screen. */
    private val calling = HashMap<String, String>()

    /** True while the home screen is showing, so that starting a block does not bounce it. */
    var homeInFront = false

    private val run = Runnable { sync() }

    /** Several changes in a row, or a change made while syncing, are handled once. */
    fun changed() {
        main.removeCallbacks(run)
        main.post(run)
    }

    fun attach(guard: NotificationGuard) {
        this.guard = guard
        locked = false
        changed()
    }

    fun detach(guard: NotificationGuard) {
        if (this.guard !== guard) return
        this.guard = null
        calling.clear()
    }

    /** An internet call rings without the phone being "in a call", so its notification says so. */
    fun callPosted(key: String, packageName: String) {
        calling[key] = packageName
    }

    fun notificationGone(key: String) {
        calling.remove(key)
    }

    private var due = 0L
    private var repeats = 0
    private var repeatAt = 0L

    /**
     * Repeats the end-of-period signal until Still is in front, a call starts or a minute is up.
     * Each repeat is an alarm that wakes the phone. One that Android held back, on a phone left
     * idle, is dropped with the rest, so that nothing sounds long after its time.
     */
    private val again = AlarmManager.OnAlarmListener {
        if (!homeInFront && !inCall() && SystemClock.elapsedRealtime() - repeatAt < REPEAT_MS) {
            signal()
            repeatLater()
        }
    }

    private fun repeatLater() {
        if (repeats-- <= 0) return
        repeatAt = SystemClock.elapsedRealtime() + REPEAT_MS
        val alarms = app.getSystemService(AlarmManager::class.java)
        runCatching { alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, repeatAt, "still-again", again, main) }
    }

    private fun signal() = Chime.signal(
        app, prefs.chime, prefs.vibrate, if (prefs.silencing) prefs.ringerAtStart else ringerMode(), prefs.chimeTone,
    )

    /** Told after every sync, so that the home screen on show follows a change made from the tile. */
    var watcher: (() -> Unit)? = null

    fun sync() {
        main.removeCallbacks(run)
        val now = System.currentTimeMillis()
        // Due is when the period on show runs out by itself; a button pressed before then is silent.
        val ran = due != 0L && now >= due - 1000
        val session = prefs.session(now)
        due = if (session == null || session.paused) 0L else now + session.periodRemaining(now)
        if (ran) {
            signal()
            app.getSystemService(AlarmManager::class.java).cancel(again)
            repeats = if (prefs.chimeRepeat) REPEATS else 0
            repeatLater()
        }
        val shut = session != null && !session.isOpen(now)
        if (shut) allowed = allowedPackages()
        silence(shut)
        grayscale?.apply(shut)
        val running = session?.takeIf { !it.paused }
        val resting = running?.isBreak(now) == true
        val sound = when {
            running == null -> Sound.OFF
            resting -> prefs.breakSound
            shut -> prefs.sound
            else -> Sound.OFF
        }
        if (sound != Sound.OFF || noise.isInitialized()) {
            val volume = if (resting) prefs.breakVolume else prefs.soundVolume
            noise.value.set(sound, running?.let { now + it.periodRemaining(now) } ?: 0, volume, yielding = resting)
        }
        val began = shut && !locked
        locked = shut
        if (began) {
            pauseOthers()
            guard?.holdAll()
        }
        if (session != null && lockReady(app)) LockService.start(app) else LockService.stop(app)

        // Come back at the next change: the end of a period, or the next routine. The alarm
        // covers a phone that is asleep, or this process having gone.
        // A paused block changes nothing by itself until the pause is too old to keep.
        val next = when {
            session == null -> prefs.nextRoutine(now)
            session.paused -> session.pausedAt + FocusSession.MAX_PAUSE + 1
            else -> now + session.periodRemaining(now)
        }
        val wake = PendingIntent.getBroadcast(
            app, 0, Intent(app, SyncReceiver::class.java).setAction(SyncReceiver.ALARM), PendingIntent.FLAG_IMMUTABLE,
        )
        val alarms = app.getSystemService(AlarmManager::class.java)
        alarms.cancel(exact)
        if (next == null) {
            alarms.cancel(wake)
        } else {
            main.postDelayed(run, (next - now).coerceAtLeast(500))
            // Two alarms share the work. One survives this process going, and is on time on a phone
            // left idle only if "Alarms & reminders" is allowed; otherwise Android may hold it back.
            // The other, with a listener, is exact while this process lives (it does during a block,
            // held up by the lock service) and needs no permission, but waits out deep idle.
            val exactly = exactTiming(app) && runCatching {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, wake)
            }.isSuccess
            if (!exactly) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, wake)
            runCatching { alarms.setExact(AlarmManager.RTC_WAKEUP, next, "still-sync", exact, main) }
        }
        watcher?.invoke()
    }

    private val exact = AlarmManager.OnAlarmListener { sync() }

    /**
     * The app now in front, as seen by the lock. [arrived] is true when it has only just
     * opened, which is counted; an app already open when a block starts is not.
     */
    fun front(packageName: String, activity: String, arrived: Boolean) {
        if (!locked) return
        val session = prefs.session()
        if (session == null || session.isOpen(System.currentTimeMillis())) return sync()
        val free = permits(packageName) && !DefaultApps.matches(packageName, activity)
        if (!app.apps.loaded || free || ConfirmIdentity.matches(packageName, activity)) {
            visitor = ""
            return
        }
        val time = SystemClock.uptimeMillis()
        if (packageName != visitor) {
            visitor = packageName
            visitorSince = time
            uncounted = arrived
        }
        // A ringing app's call notification can land a moment after its screen, so wait for it.
        if (guard != null && time - visitorSince < CALL_GRACE_MS) return
        // Never pull someone out of a call, whichever app it is in.
        if (inCall()) return
        if (app.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        if (!app.getSystemService(PowerManager::class.java).isInteractive) return
        if (bounce() && uncounted) {
            uncounted = false
            prefs.count(Tally.stop(packageName))
        }
    }

    private fun permits(packageName: String) =
        packageName in allowed || packageName == app.packageName || calling.containsValue(packageName)

    private fun inCall() = app.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL

    private fun bounce(): Boolean {
        if (homeInFront) return false
        val now = SystemClock.uptimeMillis()
        if (now - bouncedAt < 900) return false
        bouncedAt = now
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return runCatching { app.startActivity(home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /**
     * The allowed apps, music if wanted, the three that are always allowed, and what a phone
     * needs to stay usable and safe: keyboards, calls, alarms, emergency screens and the
     * system's own pickers.
     */
    private fun allowedPackages(): Set<String> {
        val set = HashSet(SYSTEM)
        app.apps.always.forEach { set.add(it.packageName) }
        AppKey.resolveAll(prefs.allowed, app.apps.apps).forEach { set.add(it.packageName) }
        if (prefs.music) app.apps.music.forEach { set.add(it.packageName) }
        if (prefs.banking) app.apps.bankingOpen.forEach { set.add(it.packageName) }
        app.getSystemService(InputMethodManager::class.java).enabledInputMethodList
            .forEach { set.add(it.packageName) }
        runCatching { app.getSystemService(TelecomManager::class.java).defaultDialerPackage }
            .getOrNull()?.let(set::add)
        Intent(AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(app.packageManager)?.let { set.add(it.packageName) }
        return set
    }

    // --- Notifications ---

    /** How long to put a notification away for, or null to let it through. */
    fun holdFor(packageName: String): Long? {
        if (!locked || !prefs.silence || !app.apps.loaded || permits(packageName)) return null
        val now = System.currentTimeMillis()
        val session = prefs.session(now) ?: return null
        return session.periodRemaining(now).takeIf { it > 0 && !session.isOpen(now) }
    }

    /** Stops whatever a blocked app is playing. Needs notification access. */
    private fun pauseOthers() {
        if (guard == null || !app.apps.loaded || inCall()) return
        runCatching {
            app.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(app, NotificationGuard::class.java))
                .filterNot { permits(it.packageName) }
                .forEach { it.transportControls.pause() }
        }
    }

    private val grayscale by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= 35) Grayscale(app, prefs) else null
    }

    val canSilence get() = app.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    /**
     * Do Not Disturb that lets every call, alarm, message and media through, so that only
     * other noise is stopped; blocked apps' notifications are put away by [NotificationGuard].
     * Only undoes what it did itself: a Do Not Disturb you set stays set.
     */
    private fun silence(shut: Boolean) {
        if (!canSilence) return
        val manager = app.getSystemService(NotificationManager::class.java)
        val wanted = shut && prefs.silence
        if (wanted && !prefs.silencing) {
            if (manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) return
            // From Android 15 this policy is Still's own; before, it is the phone's, so keep it.
            if (Build.VERSION.SDK_INT < 35) prefs.savedPolicy = manager.notificationPolicy.let {
                listOf(it.priorityCategories, it.priorityCallSenders, it.priorityMessageSenders, it.suppressedVisualEffects)
            }
            prefs.ringerAtStart = ringerMode()
            manager.notificationPolicy = openPolicy()
            manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            prefs.silencing = true
        } else if (!wanted && prefs.silencing) {
            manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            val old = prefs.savedPolicy
            if (Build.VERSION.SDK_INT < 35 && old.size == 4) {
                manager.notificationPolicy = Policy(old[0], old[1], old[2], old[3])
            }
            prefs.silencing = false
        }
    }

    private fun ringerMode() = app.getSystemService(AudioManager::class.java).ringerMode

    private fun openPolicy(): Policy {
        var categories = Policy.PRIORITY_CATEGORY_CALLS or Policy.PRIORITY_CATEGORY_REPEAT_CALLERS or
            Policy.PRIORITY_CATEGORY_MESSAGES
        if (Build.VERSION.SDK_INT >= 28) {
            categories = categories or Policy.PRIORITY_CATEGORY_ALARMS or Policy.PRIORITY_CATEGORY_MEDIA
        }
        if (Build.VERSION.SDK_INT >= 30) {
            categories = categories or Policy.PRIORITY_CATEGORY_CONVERSATIONS
            return Policy(
                categories, Policy.PRIORITY_SENDERS_ANY, Policy.PRIORITY_SENDERS_ANY, 0,
                Policy.CONVERSATION_SENDERS_ANYONE,
            )
        }
        return Policy(categories, Policy.PRIORITY_SENDERS_ANY, Policy.PRIORITY_SENDERS_ANY)
    }

    companion object {
        private const val CALL_GRACE_MS = 800L
        private const val REPEAT_MS = 6000L
        private const val REPEATS = 10
        private val SYSTEM = listOf(
            "android", "com.android.systemui",
            "com.android.phone", "com.android.server.telecom", "com.android.incallui",
            "com.android.emergency", "com.google.android.apps.safetyhub",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.intentresolver", "com.android.documentsui", "com.google.android.documentsui",
            "com.google.android.providers.media.module", "com.android.providers.media.module",
            "com.google.android.photopicker", "com.android.credentialmanager", "com.google.android.gms",
        )

        /** Android 12 began asking before an app may set an alarm for an exact time. */
        fun exactTiming(context: Context) = Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

        /** Usage access tells Still which app opened. */
        @Suppress("DEPRECATION")
        fun usageAllowed(context: Context): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            return mode == AppOpsManager.MODE_ALLOWED
        }

        /**
         * Android lets the default home app come to the front from the background, so being
         * the default is all the lock needs besides usage access.
         */
        fun lockReady(context: Context) = usageAllowed(context) && DefaultHome.isDefault(context)

        fun notificationAccess(context: Context): Boolean {
            val on = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val own = ComponentName(context, NotificationGuard::class.java)
            return on.split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}

/** Woken at the next change, and after a restart, so that a block carries on by itself. */
class SyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        (context.applicationContext as StillApp).blocks.sync()
    }

    companion object {
        /** The action of Still's own alarm. */
        const val ALARM = "app.still.launcher.SYNC"
        private val ACTIONS = setOf(
            ALARM,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            // Sent when "Alarms & reminders" is allowed, so that a pending alarm is set exactly.
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
