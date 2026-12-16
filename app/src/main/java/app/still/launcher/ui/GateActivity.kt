package app.still.launcher.ui

import android.content.Intent
import android.os.Bundle
import android.os.PowerManager

/**
 * The wait for an app reached from outside Still: a link, a notification or the recent apps. It
 * lies over that app in a task of its own, so that Open leaves the app on the very screen it was
 * showing. Launching the app again would put its front page over what the link had opened.
 */
class GateActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent.getStringExtra(EXTRA_APP)
        val app = apps.apps.firstOrNull { it.key == key } ?: return close()
        afterPause(app, onLeave = ::goHome) {
            still.watch.opened(app.packageName)
            close()
        }
    }

    override fun onStop() {
        super.onStop()
        // Gone elsewhere: nothing to keep. With the screen off it stays, so that the app is still
        // covered when the screen comes back.
        if (getSystemService(PowerManager::class.java).isInteractive) close()
    }

    override fun onBack() {
        goHome()
    }

    private fun goHome() {
        if (isFinishing) return
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        close()
    }

    @Suppress("DEPRECATION")
    private fun close() {
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_APP = "app"
    }
}
