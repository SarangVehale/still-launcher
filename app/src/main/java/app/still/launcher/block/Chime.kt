package app.still.launcher.block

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

    /**
     * Plays as media, which Do Not Disturb lets through, and so at the media volume. The caller
     * says whether the phone is on silent: under Do Not Disturb its ringer mode cannot be trusted.
     */
    fun play(quiet: Boolean) {
        if (quiet) return
        val samples = ShortArray(NOTE * 2) { i ->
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
