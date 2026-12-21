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
import app.still.launcher.core.ChimeTone
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * What marks the end of a round or a break: a few soft notes, made here so that no sound file is
 * carried, and a short buzz. A phone on vibrate only buzzes; one on silent says nothing.
 */
object Chime {
    private const val RATE = 22_050

    private data class Shape(val pitches: List<Double>, val length: Int, val decay: Double, val ring: Double)

    /**
     * [ringer] is the phone's ringer mode before Do Not Disturb, which hides the real one.
     */
    fun signal(context: Context, sound: Boolean, buzz: Boolean, ringer: Int, tone: ChimeTone) {
        if (sound && ringer == AudioManager.RINGER_MODE_NORMAL) play(tone)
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
    fun play(tone: ChimeTone) {
        // Pitches in order, each note's length in thousandths of a second, how fast it dies
        // away, and how much of the octave above rings with it.
        val (pitches, length, decay, ring) = when (tone) {
            ChimeTone.NOTES -> Shape(listOf(659.26, 880.0), 350, 9.0, 0.0)
            ChimeTone.BELL -> Shape(listOf(783.99), 900, 4.0, 0.45)
            ChimeTone.WOOD -> Shape(listOf(523.25, 523.25, 659.26), 160, 28.0, 0.25)
            ChimeTone.RISE -> Shape(listOf(523.25, 659.26, 783.99, 1046.5), 200, 11.0, 0.0)
        }
        val note = RATE * length / 1000
        val samples = ShortArray(note * pitches.size) { i ->
            val pitch = pitches[i / note]
            val time = (i % note).toDouble() / RATE
            val swell = (time * 200).coerceAtMost(1.0) * exp(-time * decay)
            val wave = (sin(2 * PI * pitch * time) + ring * sin(4 * PI * pitch * time)) / (1 + ring)
            (wave * swell * Short.MAX_VALUE * 0.5).toInt().toShort()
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
            Handler(Looper.getMainLooper()).postDelayed({ track.release() }, samples.size * 1000L / RATE + 500)
        }
    }
}
