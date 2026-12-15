package app.still.launcher.block

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.still.launcher.StillApp

/**
 * Optional. During a block, notifications from apps that are not allowed are put away until
 * it ends, when Android brings them back. Calls and alarms are never touched. Only the
 * sender and kind of a notification are looked at, never its text.
 */
class NotificationGuard : NotificationListenerService() {
    private val blocks get() = (application as StillApp).blocks

    override fun onListenerConnected() {
        blocks.attach(this)
        runCatching { activeNotifications }.getOrNull()?.forEach(::noteCall)
    }

    override fun onListenerDisconnected() = blocks.detach(this)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        noteCall(sbn)
        hold(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) = blocks.notificationGone(sbn.key)

    private fun noteCall(sbn: StatusBarNotification) {
        if (sbn.notification.category == Notification.CATEGORY_CALL) {
            blocks.callPosted(sbn.key, sbn.packageName)
        } else {
            // The same notification may turn into "missed call": the app is shut again then.
            blocks.notificationGone(sbn.key)
        }
    }

    fun holdAll() {
        runCatching { activeNotifications }.getOrNull()?.forEach(::hold)
    }

    private fun hold(sbn: StatusBarNotification) {
        val kind = sbn.notification.category
        if (sbn.isOngoing || kind == Notification.CATEGORY_CALL || kind == Notification.CATEGORY_ALARM ||
            sbn.notification.fullScreenIntent != null
        ) {
            return
        }
        val time = blocks.holdFor(sbn.packageName) ?: return
        runCatching { snoozeNotification(sbn.key, time) }
    }
}
