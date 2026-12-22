package app.still.launcher.block

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.still.launcher.R
import app.still.launcher.StillApp
import app.still.launcher.str
import app.still.launcher.ui.HomeActivity

/**
 * A Quick Settings tile that starts the block, pauses it and picks it up again. It only reads
 * and changes what Still already keeps; it can neither end a block nor change a setting. A
 * block that would need a parachute that is not there opens Still, where that is explained.
 */
class FocusTile : TileService() {
    private val app get() = application as StillApp

    override fun onStartListening() = refresh()

    override fun onClick() {
        // On the lock screen the phone has to be opened first; Android asks for that itself.
        unlockAndRun {
            if (Press.press(app) == Press.Outcome.NEEDS_PARACHUTE) open()
            refresh()
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val session = app.prefs.session()
        tile.label = str(R.string.focus)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
        // What a press does now: before Android 10 the label has to say it, as there is no subtitle.
        val action = when {
            session == null -> str(R.string.start)
            session.paused -> str(R.string.resume)
            else -> str(R.string.pause)
        }
        tile.state = if (session != null && !session.paused) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = action
        } else {
            tile.label = "${str(R.string.focus)}: $action"
        }
        tile.updateTile()
    }

    private fun open() {
        val intent = Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE),
            )
        } else {
            // The PendingIntent form arrived in Android 14; older phones have only this one.
            @Suppress("DEPRECATION")
            @SuppressLint("StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
