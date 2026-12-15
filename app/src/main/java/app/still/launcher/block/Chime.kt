package app.still.launcher.block

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * What marks the end of a round or a break: two soft notes, made here so that no sound file is
 * carried, and a short buzz. A phone on vibrate only buzzes; one on silent says nothing.
 */
object Chime {
    private const val RATE = 22_050
    private const val NOTE = RATE * 35 / 100

    /**
     * [ringer] is the phone's ringer mode before Do Not Disturb, which hides the real one.
     */
    fun signal(context: Context, sound: Boolean, buzz: Boolean, ringer: Int) {
        if (sound && ringer == AudioManager.RINGER_MODE_NORMAL) play()
        if (buzz && ringer != AudioManager.RINGER_MODE_SILENT) buzz(context)
    }

    /** Alarm vibrations pass Do Not Disturb, which Still sets up to let alarms through. */
    @Suppress("DEPRECATION")
    private fun buzz(context: Context) {
        runCatching {
            val vibrator = context.getSystemService(Vibrator::class.java)
            if (!vibrator.hasVibrator()) return
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 90, 110, 140), -1), attributes)
        }
    }

    /** Plays as media, which Do Not Disturb lets through, and so at the media volume. */
    private fun play() {        val samples = ShortArray(NOTE * 2) { i ->
            val pitch = if (i < NOTE) 659.26 else 880.0
            val time = (i % NOTE).toDouble() / RATE
            val swell = (time * 200).coerceAtMost(1.0) * exp(-time * 9)
            (sin(2 * PI * pitch * time) * swell * Short.MAX_VALUE * 0.5).toInt().toShort()
        }
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            Handler(Looper.getMainLooper()).postDelayed({ track.release() }, 1500)
        }
    }
}
