package app.still.launcher.core

import kotlin.math.PI
import kotlin.math.sin

/** Focus sounds, made from random numbers as they play: nothing is recorded or shipped. */
enum class Sound { OFF, RAIN, WAVES, WHITE, CITY }

class Noise(private val sound: Sound, private val rate: Int, seed: Int = 1) {
    private var state = if (seed == 0) 1 else seed
    private var low = 0f
    private var deep = 0f
    private var drop = 0f
    private var at = 0L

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
            val value = when (sound) {
                Sound.OFF -> 0f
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
            }
            out[i] = (value * volume * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            at++
        }
    }
}
