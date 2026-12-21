package app.still.launcher.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import app.still.launcher.block.Blocks
import app.still.launcher.block.NotificationGuard

/**
 * What Android can let Still use, and how each is asked for. Before anything that reads
 * something, Still says what it reads, what for and where it stays, and waits for a yes. The
 * home app and the calendar then have Android's own pop-ups; the others are switches that only
 * Android's settings can show.
 */
enum class Access(
    val title: String,
    val why: String,
    private val disclosure: String,
    private val next: String,
) {
    HOME(
        "Home app",
        "So Still appears when you press Home, and can bring you back to the timer.",
        "Still would like to be your home screen: what you see when you press the Home button.\n\n" +
            "That is how it brings you back to the timer during a focus block. Being your home screen " +
            "does not let Still collect anything.",
        "Android will ask you to confirm.",
    ),
    USAGE(
        "Usage access",
        "So Still can tell which app you have opened, to block it or ask you to wait.",
        "Still would like to see which app is open, and for how long you use each app.\n\n" +
            "During a focus block, if you open an app you have not allowed, Still sends you back to the " +
            "timer. Outside a block, if you open an app that has a wait from a link or a notification, " +
            "Still asks first. So, unless you switch this off in Settings, it checks which app is in front " +
            "whenever your screen is on, even while you are not using Still. It also adds up your screen " +
            "time for the Stats tab and checks your daily limit.\n\n" +
            "This stays on your phone. Nothing is sent anywhere.",
        "The next screen is Android's own switch for Still: turn it on, then press back.",
    ),
    CALENDAR(
        "Calendar",
        "To show what is coming up this week.",
        "Still would like to read your calendar, so that it can show what is coming up this week on the " +
            "home screen, with a Join button for video calls.\n\n" +
            "It only looks. It never changes your events, and they stay on your phone.",
        "Android will ask you to allow it.",
    ),
    NOTIFICATIONS(
        "Notification access",
        "To hide notifications from apps that are not allowed, during a block.",
        "Still would like to see your notifications, so that during a focus block it can quietly hide " +
            "the ones from apps you have not allowed, and pause music or video that those apps are playing.\n\n" +
            "It only notices which app sent each one, and whether it is a call, an alarm or something else. " +
            "It never reads what they say. Calls and alarms always come through.",
        "The next screen is Android's own switch for Still: turn it on, then press back.",
    ),
    DO_NOT_DISTURB(
        "Do Not Disturb access",
        "To keep your phone quiet during a block.",
        "Still would like to switch on Do Not Disturb while a focus block runs, and switch it off when " +
            "the block ends. It can also turn the screen grey for that time.\n\n" +
            "Calls, messages, alarms and music still come through. Still reads none of them.",
        "The next screen is Android's own switch for Still: turn it on, then press back.",
    ),
    ALARMS(
        "Alarms & reminders",
        "So the end of a round or a break sounds on time, even with the phone left lying still.",
        "Still would like to set alarms for an exact time, so that the end of a focus time or a break " +
            "is not held back while your phone rests.\n\n" +
            "It is used only for the timer and your routines. It reads nothing.",
        "The next screen is Android's own switch for Still: turn it on, then press back.",
    );

    /** Whether this Android version has the thing to ask for. */
    val offered get() = this != ALARMS || Build.VERSION.SDK_INT >= 31

    fun granted(activity: BaseActivity): Boolean = when (this) {
        HOME -> DefaultHome.isDefault(activity)
        USAGE -> Blocks.usageAllowed(activity)
        CALENDAR -> activity.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        NOTIFICATIONS -> Blocks.notificationAccess(activity)
        DO_NOT_DISTURB ->
            activity.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        ALARMS -> Blocks.exactTiming(activity)
    }

    fun request(activity: BaseActivity) {
        // Something already allowed can only be taken back in Android's settings.
        if (!granted(activity)) return disclose(activity)
        when (this) {
            HOME -> DefaultHome.request(activity)
            CALENDAR -> activity.open(appInfo(activity))
            else -> openSwitch(activity)
        }
    }

    /** Says in plain words what Still reads, what for and where it stays, and waits for a yes. */
    private fun disclose(activity: BaseActivity) {
        activity.sheet.confirm(
            "Allow $title?", "$disclosure\n\n$next",
            yes = "Agree and continue", no = "Not now",
        ) {
            when (this) {
                HOME -> DefaultHome.request(activity)
                CALENDAR -> requestCalendar(activity)
                else -> openSwitch(activity)
            }
        }
    }

    /**
     * Android 13 and later greys out, or refuses, the usage and notification switches for an app
     * installed from a downloaded file, until restricted settings are allowed by hand.
     */
    fun mayBeRestricted(activity: BaseActivity): Boolean {
        // Android does not restrict the alarm switch.
        if (Build.VERSION.SDK_INT < 33 || this == ALARMS) return false
        val source = activity.packageManager.getInstallSourceInfo(activity.packageName).packageSource
        return source == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
            source == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
    }

    /** What to do when the switch is still off after a visit to it. */
    fun explainRestricted(activity: BaseActivity) {
        activity.sheet.confirm(
            "$title is still off",
            "If Android said this is a restricted setting, it is because Still was installed from a " +
                "downloaded file. Open Still's app info, press the three dots at the top right and choose " +
                "Allow restricted settings. Then come back and allow it again.",
            yes = "Open app info", no = "Not now",
        ) { activity.open(appInfo(activity)) }
    }

    private fun requestCalendar(activity: BaseActivity) {
        val permission = Manifest.permission.READ_CALENDAR
        // Once Android stops asking, only its own settings can grant it.
        val refused = activity.prefs.askedCalendar && !activity.shouldShowRequestPermissionRationale(permission)
        if (refused) {
            activity.open(appInfo(activity))
        } else {
            activity.prefs.askedCalendar = true
            activity.requestPermissions(arrayOf(permission), CALENDAR_REQUEST)
        }
    }

    private fun openSwitch(activity: BaseActivity) {
        activity.awaitingSwitch = this
        val own = Uri.fromParts("package", activity.packageName, null)
        when (this) {
            USAGE -> activity.open(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, own),
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            )
            NOTIFICATIONS -> {
                val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                if (Build.VERSION.SDK_INT >= 30) {
                    val guard = ComponentName(activity, NotificationGuard::class.java).flattenToString()
                    val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, guard)
                    activity.open(detail, list)
                } else {
                    activity.open(list)
                }
            }
            DO_NOT_DISTURB -> activity.open(
                // Not in the public SDK; where it is missing the list opens instead.
                Intent("android.settings.NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS", own),
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
            )
            ALARMS -> if (Build.VERSION.SDK_INT >= 31) {
                activity.open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, own), appInfo(activity))
            }
            else -> Unit
        }
    }

    companion object {
        const val CALENDAR_REQUEST = 51

        fun offered() = entries.filter { it.offered }

        fun appInfo(activity: BaseActivity) =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
    }
}

/** Opens the first of these that the phone has. */
fun BaseActivity.open(vararg intents: Intent) {
    if (intents.none { runCatching { startActivity(it) }.isSuccess }) {
        Toast.makeText(this, "Open Android settings and search for it", Toast.LENGTH_LONG).show()
    }
}

private const val PRIVACY_POLICY = "https://sarangvehale.github.io/still-launcher/docs/privacy/"

/** Opens the policy in a browser: Still itself has no network access. */
fun BaseActivity.openPrivacyPolicy() {
    if (runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY))) }.isFailure) {
        Toast.makeText(this, PRIVACY_POLICY, Toast.LENGTH_LONG).show()
    }
}
