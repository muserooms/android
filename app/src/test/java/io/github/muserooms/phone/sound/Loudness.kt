package io.github.muserooms.phone.sound

import kotlin.math.log10

/** How loud a block of sound is, in dB below the loudest there can be. */
internal object Loudness {
    const val SILENCE = -96f

    fun of(samples: ShortArray): Float {
        if (samples.isEmpty()) return SILENCE
        var sum = 0.0
        for (s in samples) sum += s.toDouble() * s
        return maxOf(SILENCE, (10 * log10(sum / samples.size / (32_768.0 * 32_768.0) + 1e-12)).toFloat())
    }
}
