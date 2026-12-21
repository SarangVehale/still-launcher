package app.still.launcher.block

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import app.still.launcher.R
import app.still.launcher.core.Noise
import app.still.launcher.core.Sound
import kotlin.concurrent.thread

/** Plays a focus sound until its end time, fading over the last minute. Main thread only. */
class NoisePlayer(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var playing: Sound = Sound.OFF
    @Volatile private var until = 0L
    @Volatile private var current: Any? = null
    @Volatile private var ducked = false
    @Volatile private var level = 1f

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    // Calls and other players take over; the sound returns when they are done.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { ducked = it < 0 }
        .build()

    /** [percent] scales the loudness. A [yielding] sound does not start over your own music. */
    fun set(sound: Sound, end: Long, percent: Int, yielding: Boolean) {
        val wanted = if (yielding && current == null && audio.isMusicActive) Sound.OFF else sound
        until = end
        level = percent / 100f
        if (wanted == playing && (wanted == Sound.OFF || current != null)) return
        playing = wanted
        current = null
        if (wanted == Sound.OFF) {
            audio.abandonAudioFocusRequest(focus)
            return
        }
        ducked = false
        audio.requestAudioFocus(focus)
        val token = Any()
        current = token
        thread(name = "noise") { if (wanted == Sound.STREAM) loop(token) else play(wanted, token) }
    }

    /** The recording, round and round, fading and giving way like the made sounds. */
    private fun loop(token: Any) {
        val player = runCatching {
            MediaPlayer.create(context, R.raw.stream, attributes, audio.generateAudioSessionId())
        }.getOrNull() ?: return
        var volume = 0f
        runCatching {
            player.isLooping = true
            player.setVolume(0f, 0f)
            player.start()
            while (current === token) {
                val left = until - System.currentTimeMillis()
                if (left <= 0) break
                val target = if (ducked) 0f else (left / 60_000f).coerceAtMost(1f) * level
                volume += (target - volume) * 0.2f
                player.setVolume(volume, volume)
                Thread.sleep(100)
            }
        }
        player.release()
        if (current === token) current = null
    }

    private fun play(sound: Sound, token: Any) {
        val buffer = ShortArray(RATE / 10)
        val format = AudioFormat.Builder()
            .setSampleRate(RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = runCatching {
            AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
                .setBufferSizeInBytes(buffer.size * 4).build()
        }.getOrNull() ?: return
        val noise = Noise(sound, RATE)
        var volume = 0f
        runCatching {
            track.play()
            while (current === token) {
                val left = until - System.currentTimeMillis()
                if (left <= 0) break
                val target = if (ducked) 0f else (left / 60_000f).coerceAtMost(1f) * level
                volume += (target - volume) * 0.2f
                noise.fill(buffer, volume)
                if (track.write(buffer, 0, buffer.size) < 0) break
            }
        }
        track.release()
        if (current === token) current = null
    }

    private companion object {
        const val RATE = 22_050
    }
}
