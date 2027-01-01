package io.github.muserooms.voice

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The spectrogram the speech model was trained on: 32 mel bands from 60 to 3800 Hz, in dB, 8 frames for 80 ms of
 * 16 kHz sound. The training has the same sums in wakeword/mel.py of muserooms/wakeword; both are checked with its
 * tests/mel.json. For one thread.
 */
internal class MelBands {
    private val window = FloatArray(SPAN).also { w ->
        val side = (SPAN - WINDOW) / 2
        for (i in 0 until WINDOW) w[side + i] = (0.5 - 0.5 * cos(2 * PI * i / WINDOW)).toFloat()
    }
    private val filters = filters()
    private val re = FloatArray(SPAN)
    private val im = FloatArray(SPAN)
    private val turnRe = FloatArray(SPAN / 2) { cos(-2 * PI * it / SPAN).toFloat() }
    private val turnIm = FloatArray(SPAN / 2) { sin(-2 * PI * it / SPAN).toFloat() }

    /** [FRAMES] rows of [BANDS] for [PIECE] samples, scaled as the speech model wants it. */
    fun of(piece: FloatArray): FloatArray {
        require(piece.size == PIECE)
        val out = FloatArray(FRAMES * BANDS)
        var loudest = Float.NEGATIVE_INFINITY
        for (frame in 0 until FRAMES) {
            for (i in 0 until SPAN) { re[i] = piece[frame * HOP + i] * window[i]; im[i] = 0f }
            transform()
            for (band in 0 until BANDS) {
                val f = filters[band]
                var sum = 0f
                for (i in f.weights.indices) { val k = f.first + i; sum += (re[k] * re[k] + im[k] * im[k]) * f.weights[i] }
                val db = 10f * log10(max(sum, FLOOR))
                out[frame * BANDS + band] = db
                loudest = max(loudest, db)
            }
        }
        for (i in out.indices) out[i] = max(out[i], loudest - RANGE) / 10f + 2f
        return out
    }

    /** The Fourier transform of [re] and [im] in place. */
    private fun transform() {
        var j = 0
        for (i in 1 until SPAN) {
            var bit = SPAN shr 1
            while ((j and bit) != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) { val r = re[i]; re[i] = re[j]; re[j] = r; val m = im[i]; im[i] = im[j]; im[j] = m }
        }
        var size = 2
        while (size <= SPAN) {
            val half = size / 2
            val step = SPAN / size
            var start = 0
            while (start < SPAN) {
                for (k in 0 until half) {
                    val wr = turnRe[k * step]; val wi = turnIm[k * step]
                    val a = start + k; val b = a + half
                    val r = re[b] * wr - im[b] * wi; val m = re[b] * wi + im[b] * wr
                    re[b] = re[a] - r; im[b] = im[a] - m
                    re[a] += r; im[a] += m
                }
                start += size
            }
            size *= 2
        }
    }

    private class Filter(val first: Int, val weights: FloatArray)

    private fun filters(): List<Filter> {
        val low = toMel(LOW); val high = toMel(HIGH)
        val edges = DoubleArray(BANDS + 2) { toHz(low + (high - low) * it / (BANDS + 1)) }
        return List(BANDS) { b ->
            val all = DoubleArray(SPAN / 2 + 1) { k ->
                val hz = k * RATE / SPAN
                val up = (hz - edges[b]) / (edges[b + 1] - edges[b])
                val down = (edges[b + 2] - hz) / (edges[b + 2] - edges[b + 1])
                max(0.0, min(up, down)) * 2 / (edges[b + 2] - edges[b])
            }
            val first = all.indexOfFirst { it > 0 }
            Filter(first, FloatArray(all.indexOfLast { it > 0 } - first + 1) { all[first + it].toFloat() })
        }
    }

    private fun toMel(hz: Double) = if (hz < 1000) hz * 3 / 200 else 15 + ln(hz / 1000) * 27 / ln(6.4)
    private fun toHz(mel: Double) = if (mel < 15) mel * 200 / 3 else 1000 * exp((mel - 15) * ln(6.4) / 27)

    companion object {
        const val RATE = 16_000.0
        const val BANDS = 32
        const val FRAMES = 8
        const val HOP = 160
        /** 80 ms of new sound. */
        const val STEP = FRAMES * HOP
        /** With the 30 ms before it. */
        const val PIECE = STEP + 480
        private const val SPAN = 512
        private const val WINDOW = 400
        private const val LOW = 60.0
        private const val HIGH = 3_800.0
        private const val FLOOR = 1e-10f
        private const val RANGE = 80f
    }
}
