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

/**
 * What Android can let Still use, and how each is asked for. Before anything that reads
 * something, Still says what it reads, what for and where it stays, and waits for a yes. The
 * home app and the calendar then have Android's own pop-ups; the other three are switches that
 * only Android's settings can show.
 */
enum class Access(val title: String, val why: String, private val disclosure: String = "") {
    HOME("Home app", "Makes Still your home screen. The phone lock needs this too."),
    USAGE(
        "Usage access",
        "For the phone lock: which app was opened. Also screen time in Stats and a daily limit. It stays on this phone.",
        "Still reads which app is in front and how long apps were used.\n\n" +
            "While a focus block runs, also when Still is in the background, this returns you home from apps " +
            "you have not allowed. It also adds up screen time by app, day and hour for Stats, and checks " +
            "one app's time today against your daily limit.\n\n" +
            "It stays on this phone and is never sent anywhere.",
    ),
    CALENDAR(
        "Calendar",
        "Your coming week on the home screen. Read only.",
        "Still reads your calendar events: their titles, times, places and descriptions.\n\n" +
            "It uses them to show your coming week on the home screen, with a button for meeting links. " +
            "It does not change them.\n\n" +
            "They stay on this phone and are never sent anywhere.",
    ),
    NOTIFICATIONS(
        "Notification access",
        "Puts other apps' notifications away during a block. Their text is not read.",
        "Still sees which app posted a notification and what kind it is, such as a call or an alarm. " +
            "It does not read the title or the text.\n\n" +
            "While a focus block runs, also when Still is in the background, it puts away notifications " +
            "from apps you have not allowed until the block ends, and pauses media that was playing.\n\n" +
            "Nothing is sent anywhere.",
    ),
    DO_NOT_DISTURB(
        "Do Not Disturb access",
        "Keeps other sounds down during a block. Calls and alarms still ring.",
        "Still turns Do Not Disturb on while a focus block runs, and off when it ends. It can also turn " +
            "the screen grey for that time.\n\n" +
            "Calls, messages, alarms and media still come through. It reads none of them.",
    );

    fun granted(activity: BaseActivity): Boolean = when (this) {
        HOME -> DefaultHome.isDefault(activity)
        USAGE -> Blocks.usageAllowed(activity)
        CALENDAR -> activity.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        NOTIFICATIONS -> Blocks.notificationAccess(activity)
        DO_NOT_DISTURB ->
            activity.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    }

    fun request(activity: BaseActivity) {
        when {
            this == HOME -> DefaultHome.request(activity)
            // Something already allowed can only be taken back in Android's settings.
            granted(activity) -> if (this == CALENDAR) activity.open(appInfo(activity)) else openSwitch(activity)
            else -> disclose(activity)
        }
    }

    private fun disclose(activity: BaseActivity) {
        val next = if (this == CALENDAR) "" else
            "\n\nThe next screen is Still's own switch: turn it on, then press back."
        activity.sheet.confirm("Allow $title?", disclosure + next, yes = "Agree and continue", no = "Not now") {
            if (this == CALENDAR) requestCalendar(activity) else openSwitch(activity)
        }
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

private const val PRIVACY_POLICY = "https://sarangvehale.github.io/still-launcher/docs/privacy/"

/** Opens the policy in a browser: Still itself has no network access. */
fun BaseActivity.openPrivacyPolicy() {
    if (runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY))) }.isFailure) {
        Toast.makeText(this, PRIVACY_POLICY, Toast.LENGTH_LONG).show()
    }
}
