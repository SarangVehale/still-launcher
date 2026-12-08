package app.still.launcher.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import app.still.launcher.block.Blocks

/** Takes you to the Android switches the phone lock needs. Only you can turn them on. */
object LockSetup {
    fun open(activity: Activity) {
        val usage = Blocks.usageAllowed(activity)
        open(activity, if (usage) Settings.ACTION_MANAGE_OVERLAY_PERMISSION else Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }

    /** Opens a settings page on Still's own entry where Android allows it, else the list. */
    fun open(activity: Activity, action: String) {
        val own = Intent(action, Uri.fromParts("package", activity.packageName, null))
        runCatching { activity.startActivity(own) }
            .recoverCatching { activity.startActivity(Intent(action)) }
            .onFailure { Toast.makeText(activity, "Open Android settings and search for it", Toast.LENGTH_LONG).show() }
    }
}
