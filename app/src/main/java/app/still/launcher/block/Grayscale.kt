package app.still.launcher.block

import android.annotation.TargetApi
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.service.notification.Condition
import android.service.notification.ZenDeviceEffects
import app.still.launcher.R
import app.still.launcher.data.Prefs
import app.still.launcher.str
import app.still.launcher.ui.HomeActivity

/**
 * Greys the whole screen while a block runs, using Android's own Do Not Disturb "display
 * effects" (Android 15 and later). It needs the Do Not Disturb access Still may already have,
 * and no accessibility service or drawing over other apps. The rule filters nothing: calls,
 * messages and sounds are left to [Blocks.silence].
 */
@TargetApi(35)
class Grayscale(private val context: Context, private val prefs: Prefs) {
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val condition = Uri.parse("still://grayscale")

    /** Switches the grey on or off, undoing only what this did. */
    fun apply(wanted: Boolean) {
        if (!manager.isNotificationPolicyAccessGranted) return
        val enabled = wanted && prefs.grayBlocks
        runCatching {
            if (enabled && !prefs.grayOn) {
                setState(Condition.STATE_TRUE)
                prefs.grayOn = true
            } else if (!enabled && prefs.grayOn) {
                setState(Condition.STATE_FALSE)
                prefs.grayOn = false
            }
            // The setting is off: leave nothing behind in Do Not Disturb's list.
            if (!prefs.grayBlocks && prefs.grayRule.isNotEmpty()) {
                manager.removeAutomaticZenRule(prefs.grayRule)
                prefs.grayRule = ""
            }
        }
    }

    private fun setState(state: Int) {
        val id = rule()
        manager.setAutomaticZenRuleState(id, Condition(condition, str(R.string.block), state))
    }

    private fun rule(): String {
        val known = prefs.grayRule
        if (known.isNotEmpty() && manager.getAutomaticZenRule(known) != null) return known
        val effects = ZenDeviceEffects.Builder().setShouldDisplayGrayscale(true).build()
        val rule = AutomaticZenRule.Builder("Still: grey in blocks", condition)
            .setConfigurationActivity(ComponentName(context, HomeActivity::class.java))
            .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            .setDeviceEffects(effects)
            .setEnabled(true)
            .build()
        return manager.addAutomaticZenRule(rule).also { prefs.grayRule = it }
    }

    companion object {
        val supported get() = Build.VERSION.SDK_INT >= 35
    }
}
