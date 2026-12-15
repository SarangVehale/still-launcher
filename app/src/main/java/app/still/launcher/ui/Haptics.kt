package app.still.launcher.ui

import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * The feel of the launcher. A tap is a light tick that follows the phone's touch feedback
 * setting; a click, for the moments that matter (a block starting, pausing, a skip), is a short
 * pulse that does not, because that setting is often left off and then nothing would be felt.
 */
object Haptics {
    @Volatile
    var enabled = true

    fun tap(view: View) {
        if (enabled) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    @Suppress("DEPRECATION")
    fun click(view: View) {
        if (!enabled) return
        val vibrator = view.context.getSystemService(Vibrator::class.java)
        if (vibrator == null || !vibrator.hasVibrator()) return tap(view)
        runCatching {
            val effect = if (Build.VERSION.SDK_INT >= 29) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            } else {
                VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(
                effect,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).build(),
            )
        }.onFailure { tap(view) }
    }
}
