package io.github.muserooms.phone.sound

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

// The sound of a phone call: 1 channel. Each converter keeps its place between blocks.

/** Samples a second in a phone call. */
internal const val CALL_RATE = 16_000
/** Samples a second of the device's own speaker. */
internal const val SPEAKER_RATE = 48_000

/** The weights of a low-pass filter that lets through what is below [cutoff] Hz at [rate]. */
private fun lowPass(cutoff: Double, rate: Int, taps: Int): DoubleArray {
    val weights = DoubleArray(taps) { i ->
        val x = i - (taps - 1) / 2.0
        val f = cutoff / rate
        val sinc = if (x == 0.0) 2 * f else sin(2 * PI * f * x) / (PI * x)
        sinc * (0.54 - 0.46 * cos(2 * PI * i / (taps - 1)))
    }
    val sum = weights.sum()
    return DoubleArray(taps) { weights[it] / sum }
}

/** The last [size] samples. Each is kept twice, so that they always lie in one piece. */
private class Recent(private val size: Int) {
    private val kept = DoubleArray(size * 2)
    private var newest = 0

    fun push(sample: Double) {
        newest = if (newest == 0) size - 1 else newest - 1
        kept[newest] = sample
        kept[newest + size] = sample
    }

    /** These samples, newest first, weighed by every [step]th of [weights] from [first]. */
    fun weigh(weights: DoubleArray, first: Int = 0, step: Int = 1): Double {
        var sum = 0.0
        var w = first
        for (i in newest until newest + size) {
            sum += weights[w] * kept[i]
            w += step
        }
        return sum
    }
}

/** The microphone as the caller hears it, [gain] times as loud. */
internal class MicToPhone(private val gain: Double = 2.0) {
    private var steady = 0.0

    fun convert(room: ShortArray) = ShortArray(room.size) { i ->
        steady += (room[i] - steady) * 0.002  // what does not move is not sound
        // Rounds off loud sound instead of cutting it.
        (LOUDEST * tanh((room[i] - steady) * gain / LOUDEST)).toInt().toShort()
    }

    private companion object {
        const val LOUDEST = 30_000.0
    }
}

/** The caller's sound at the speaker's own rate, 48 kHz. */
internal class PhoneToSpeaker {
    private val recent = Recent(WEIGHTS.size / STEP)

    fun convert(samples: ShortArray): ShortArray {
        val out = ShortArray(samples.size * STEP)
        for (i in samples.indices) {
            recent.push(samples[i].toDouble() * STEP)
            // Between two samples there would be zeros: their weights are left out.
            for (part in 0 until STEP) {
                out[i * STEP + part] = recent.weigh(WEIGHTS, part, STEP).toInt().coerceIn(-32_768, 32_767).toShort()
            }
        }
        return out
    }

    private companion object {
        const val STEP = SPEAKER_RATE / CALL_RATE
        /** Flat up to 7 kHz, the top of a call in mSBC: without it the caller sounds muffled. */
        val WEIGHTS = lowPass(7_600.0, SPEAKER_RATE, 144)
    }
}
