package app.still.launcher.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Focus sounds. All but [Sound.STREAM] are made from random numbers as they play; that one is a
 * public-domain recording carried in the app (see NOTICE).
 */
/** The end of a round or break: each is a few made notes. */
enum class ChimeTone { NOTES, BELL, WOOD, RISE }

enum class Sound { OFF, RAIN, WAVES, WHITE, CITY, BROWN, BREEZE, BROOK, CAMPFIRE, HEATER, TICKING, STREAM }

class Noise(private val sound: Sound, private val rate: Int, seed: Int = 1) {
    private var state = if (seed == 0) 1 else seed
    private var low = 0f
    private var deep = 0f
    private var drop = 0f
    private var at = 0L
    private var brown = 0f
    private var crackle = 0f
    private var bubble = 0f
    private var phase = 0.0
    private var pitch = 0.0

    private fun random(): Float {
        // Xorshift: fast, and more than random enough to listen to.
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        return state / 2147483648f
    }

    private fun swell(seconds: Float) =
        0.5f + 0.5f * sin(2 * PI * (at % (seconds * rate).toLong()) / (seconds * rate)).toFloat()

    fun fill(out: ShortArray, volume: Float) {
        for (i in out.indices) {
            val white = random()
            low += (white - low) * 0.12f
            deep += (white - deep) * 0.012f
            brown = (brown + white * 0.02f) / 1.02f
            val value = when (sound) {
                // A recording is played from its file, not made here.
                Sound.OFF, Sound.STREAM -> 0f
                Sound.WHITE -> white * 0.18f
                Sound.RAIN -> {
                    // A hiss with the odd heavier drop.
                    if (random() > 0.9994f) drop = 0.5f
                    drop *= 0.992f
                    (white - low) * 0.14f + low * 0.35f + white * drop
                }
                Sound.WAVES -> {
                    val swell = swell(9f)
                    low * 0.9f * swell * swell + deep * 1.2f
                }
                Sound.CITY -> deep * 2.4f + low * 0.08f * swell(23f)
                Sound.BROWN -> brown * 2f
                // Two swells out of step, so that the gusts do not repeat soon.
                Sound.BREEZE -> low * 0.8f * swell(7f) * swell(11f) + deep * 1.3f
                Sound.BROOK -> {
                    // A thin hiss under short, rising bubbles of many pitches.
                    if (random() > 0.996f) {
                        bubble = 0.16f
                        pitch = 2 * PI * (500 + 700 * (random() + 1)) / rate
                    }
                    bubble *= 0.994f
                    pitch *= 1.0004
                    phase += pitch
                    (white - low) * 0.06f + low * 0.2f + sin(phase).toFloat() * bubble * 1.5f
                }
                Sound.CAMPFIRE -> {
                    if (random() > 0.9995f) crackle = 0.35f + 0.25f * (random() + 1)
                    crackle *= 0.985f
                    deep * 1.6f * (0.8f + 0.2f * swell(5f)) + low * 0.04f + white * crackle
                }
                Sound.HEATER -> {
                    val hum = 2 * PI * (at % rate) / rate
                    deep * 1.7f + low * 0.13f + (sin(hum * 100) * 0.025 + sin(hum * 200) * 0.012).toFloat()
                }
                Sound.TICKING -> {
                    // Two ticks a second, the second one lower, like a kitchen timer.
                    val beat = (rate / 2).toLong()
                    val t = (at % beat).toFloat() / rate
                    if (t < 0.03f) {
                        val tone = if (at / beat % 2 == 0L) 2100 else 1600
                        (sin(2 * PI * tone * t) * exp(-t * 180.0)).toFloat() * 0.8f
                    } else {
                        0f
                    }
                }
            }
            out[i] = (value * volume * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            at++
        }
    }
}
