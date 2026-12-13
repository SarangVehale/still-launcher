package app.still.launcher.block

import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Android asks for a receiver before it lets an app lock the screen; it does nothing else. */
class ScreenLockAdmin : DeviceAdminReceiver()

/**
 * Turns the screen off and locks it, as a device admin allowed to do only that. Android then
 * asks for the PIN rather than a fingerprint at the next unlock.
 */
object ScreenLock {
    private fun manager(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

    private fun admin(context: Context) = ComponentName(context, ScreenLockAdmin::class.java)

    fun allowed(context: Context) = manager(context).isAdminActive(admin(context))

    fun lock(context: Context) {
        runCatching { manager(context).lockNow() }
    }

    /** Android's own screen, where it is switched on or refused. */
    fun request(activity: Activity, why: String): Boolean = runCatching {
        activity.startActivity(
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(activity))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, why),
        )
    }.isSuccess

    /** Gives it back, which also lets Still be uninstalled in the usual way. */
    fun remove(context: Context) {
        if (allowed(context)) manager(context).removeActiveAdmin(admin(context))
    }
}
