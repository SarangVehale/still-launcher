package app.still.launcher.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

/** Takes you to the Android switches Still can use. Only you can turn them on. */
object LockSetup {
    /** Opens a settings page on Still's own entry where Android allows it, else the list. */
    fun open(activity: Activity, action: String) {
        val own = Intent(action, Uri.fromParts("package", activity.packageName, null))
        runCatching { activity.startActivity(own) }
            .recoverCatching { activity.startActivity(Intent(action)) }
            .onFailure { Toast.makeText(activity, "Open Android settings and search for it", Toast.LENGTH_LONG).show() }
    }
}
