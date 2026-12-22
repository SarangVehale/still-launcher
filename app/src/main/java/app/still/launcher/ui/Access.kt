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
import app.still.launcher.R
import app.still.launcher.block.Blocks
import app.still.launcher.block.NotificationGuard
import app.still.launcher.str

/**
 * What Android can let Still use, and how each is asked for. Before anything that reads
 * something, Still says what it reads, what for and where it stays, and waits for a yes. The
 * home app and the calendar then have Android's own pop-ups; the others are switches that only
 * Android's settings can show.
 */
enum class Access(
    private val titleRes: Int,
    private val whyRes: Int,
    private val disclosureRes: Int,
    private val nextRes: Int,
) {
    HOME(
        R.string.home_app,
        R.string.so_still_appears_when_you_press,
        R.string.still_would_like_to_be_your,
        R.string.android_will_ask_you_to_confirm,
    ),
    USAGE(
        R.string.usage_access,
        R.string.so_still_can_tell_which_app,
        R.string.still_would_like_to_see_which,
        R.string.the_next_screen_is_android_s,
    ),
    CALENDAR(
        R.string.calendar,
        R.string.to_show_what_is_coming_up,
        R.string.still_would_like_to_read_your,
        R.string.android_will_ask_you_to_allow,
    ),
    NOTIFICATIONS(
        R.string.notification_access,
        R.string.to_hide_notifications_from_apps_that,
        R.string.still_would_like_to_see_your,
        R.string.the_next_screen_is_android_s,
    ),
    DO_NOT_DISTURB(
        R.string.do_not_disturb_access,
        R.string.to_keep_your_phone_quiet_during,
        R.string.still_would_like_to_switch_on,
        R.string.the_next_screen_is_android_s,
    ),
    ALARMS(
        R.string.alarms_reminders,
        R.string.so_the_end_of_a_round,
        R.string.still_would_like_to_set_alarms,
        R.string.the_next_screen_is_android_s,
    );

    val title get() = str(titleRes)
    val why get() = str(whyRes)
    private val disclosure get() = str(disclosureRes)
    private val next get() = str(nextRes)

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
            str(R.string.allow_title, title), "$disclosure\n\n$next",
            yes = str(R.string.agree_and_continue), no = str(R.string.not_now),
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
            str(R.string.is_still_off, title),
            str(R.string.if_android_said_this_is_a),
            yes = str(R.string.open_app_info), no = str(R.string.not_now),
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
        Toast.makeText(this, str(R.string.open_android_settings_and_search_for), Toast.LENGTH_LONG).show()
    }
}

private const val PRIVACY_POLICY = "https://sarangvehale.github.io/still-launcher/docs/privacy/"

/** Opens the policy in a browser: Still itself has no network access. */
fun BaseActivity.openPrivacyPolicy() {
    if (runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY))) }.isFailure) {
        Toast.makeText(this, PRIVACY_POLICY, Toast.LENGTH_LONG).show()
    }
}
