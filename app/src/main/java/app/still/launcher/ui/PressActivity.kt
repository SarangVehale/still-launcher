package app.still.launcher.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import app.still.launcher.StillApp
import app.still.launcher.block.Press

/**
 * Behind the launcher shortcut: starts, pauses or resumes the block, then goes. It has no
 * window and cannot be reached from other apps; only the launcher can start it, as a shortcut.
 */
class PressActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Press.press(application as StillApp) == Press.Outcome.NEEDS_PARACHUTE) {
            startActivity(Intent(this, HomeActivity::class.java))
        }
        finish()
    }
}
