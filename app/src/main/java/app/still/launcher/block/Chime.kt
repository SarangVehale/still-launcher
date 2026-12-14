package app.still.launcher.block

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Two soft notes at the end of a round or a break, made here so that no sound file is carried. */
object Chime {
    private const val RATE = 22_050
    private const val NOTE = RATE * 35 / 100

    /** Says nothing on a phone set to silent or vibrate. */
    fun play(context: Context) {
        if (context.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val samples = ShortArray(NOTE * 2) { i ->
            val pitch = if (i < NOTE) 659.26 else 880.0
            val time = (i % NOTE).toDouble() / RATE
            val swell = (time * 200).coerceAtMost(1.0) * exp(-time * 9)
            (sin(2 * PI * pitch * time) * swell * Short.MAX_VALUE * 0.5).toInt().toShort()
        }
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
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
