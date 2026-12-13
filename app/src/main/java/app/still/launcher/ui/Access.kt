package app.still.launcher.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import app.still.launcher.block.Blocks
import app.still.launcher.block.NotificationGuard
import app.still.launcher.block.ScreenLock

/**
 * What Android can let Still use, and how each is asked for. The home app and the calendar have
 * Android's own pop-ups. The other three are switches that only Android's settings can show, so
 * Still asks first and then opens its own switch.
 */
enum class Access(val title: String, val why: String) {
    HOME("Home app", "Makes Still your home screen. The phone lock needs this too."),
    USAGE("Usage access", "For the phone lock: which app was opened. Also screen time in Stats and a daily limit. It stays on this phone."),
    CALENDAR("Calendar", "Your coming week on the home screen. Read only."),
    NOTIFICATIONS("Notification access", "Puts other apps' notifications away during a block. Their text is not read."),
    DO_NOT_DISTURB("Do Not Disturb access", "Keeps other sounds down during a block. Calls and alarms still ring."),
    SCREEN_LOCK("Screen lock", "Double tap turns the screen off. The next unlock then needs your PIN, not a fingerprint.");

    fun granted(activity: BaseActivity): Boolean = when (this) {
        HOME -> DefaultHome.isDefault(activity)
        USAGE -> Blocks.usageAllowed(activity)
        CALENDAR -> activity.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        NOTIFICATIONS -> Blocks.notificationAccess(activity)
        DO_NOT_DISTURB ->
            activity.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        SCREEN_LOCK -> ScreenLock.allowed(activity)
    }

    fun request(activity: BaseActivity) {
        // Something already allowed can only be taken back in Android's settings.
        when (this) {
            HOME -> DefaultHome.request(activity)
            CALENDAR -> requestCalendar(activity)
            SCREEN_LOCK -> requestScreenLock(activity)
            else -> if (granted(activity)) openSwitch(activity) else activity.sheet.confirm(
                "Allow $title?",
                "$why\n\nAndroid has no pop-up for this one. The next screen is Still's own switch: turn it on, " +
                    "then press back.",
                yes = "Open the switch", no = "Not now",
            ) { openSwitch(activity) }
        }
    }

    private fun requestScreenLock(activity: BaseActivity) {
        if (granted(activity)) {
            activity.sheet.confirm(
                "Turn screen lock off?",
                "Double tap stops locking the screen. Needed before Still can be uninstalled.",
                yes = "Turn it off", no = "Keep it",
            ) {
                ScreenLock.remove(activity)
                activity.recreate()
            }
        } else if (!ScreenLock.request(activity, why)) {
            Toast.makeText(activity, "This phone does not offer it", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestCalendar(activity: BaseActivity) {
        val permission = Manifest.permission.READ_CALENDAR
        // Once Android stops asking, only its own settings can grant it.
        val refused = activity.prefs.askedCalendar && !activity.shouldShowRequestPermissionRationale(permission)
        if (granted(activity) || refused) {
            activity.open(appInfo(activity))
        } else {
            activity.prefs.askedCalendar = true
            activity.requestPermissions(arrayOf(permission), CALENDAR_REQUEST)
        }
    }

    private fun openSwitch(activity: BaseActivity) {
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
            else -> Unit
        }
    }

    companion object {
        const val CALENDAR_REQUEST = 51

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
