package app.still.launcher.ui

import android.app.Activity
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import app.still.launcher.core.ScreenShape

/** Much wider than tall, as opposed to merely "landscape". */
val Configuration.sideways get() = ScreenShape.sideways(screenWidthDp, screenHeightDp)

/**
 * The angle of a folding phone's hinge, read while Still is on screen. The sensor needs no
 * permission and only speaks when the angle changes. Phones without one are always flat.
 */
class Hinge(private val activity: Activity, private val onChange: () -> Unit) : SensorEventListener {
    private val sensors = activity.getSystemService(SensorManager::class.java)
    private val sensor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        sensors?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
    } else {
        null
    }
    private var angle: Float? = null
    private var shown = ScreenShape.Posture.FLAT

    val posture: ScreenShape.Posture
        get() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return ScreenShape.Posture.FLAT
            val turn = activity.display?.rotation
            return ScreenShape.posture(
                angle,
                large = activity.resources.configuration.smallestScreenWidthDp >= LARGE_DP,
                turned = turn == Surface.ROTATION_90 || turn == Surface.ROTATION_270,
            )
        }

    fun start() {
        sensor?.let { sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        sensor?.let { sensors?.unregisterListener(this) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        angle = event.values.firstOrNull()
        val now = posture
        if (now == shown) return
        shown = now
        onChange()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val LARGE_DP = 600
    }
}
