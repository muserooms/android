package io.github.muserooms.phone.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * Stops a howl: when the caller's phone hears our speaker, or we hear theirs, one tone goes around and
 * grows until it is as loud as it can be. Such a tone is taken out of the sound while it lasts. After that
 * its height only stays a little lower than the rest, enough to keep the howl from growing again. The beep
 * of an answering machine is as loud and looks the same, and the voice after it must stay clear.
 */
internal class HowlStop(private val log: (String) -> Unit = {}) {
    private val filters = List(4) { ToneFilter() }
    private var next = 0
    private var finder = ToneFinder()

    /** Changes [samples] in place. */
    fun pass(samples: ShortArray) {
        // Looks at what the filters let through: a tone they already take out is not found again.
        for (i in samples.indices) {
            var x = samples[i].toDouble()
            for (f in filters) x = f.pass(x)
            samples[i] = x.toInt().coerceIn(-32_768, 32_767).toShort()
            val hz = finder.hear(x) ?: continue
            finder = ToneFinder()
            (filters.find { it.near(hz) } ?: filters[next].also { next = (next + 1) % filters.size }).start(hz)
            log("loud tone at ${hz.toInt()} Hz taken out")
        }
    }
}

/**
 * Finds one tone as loud as sound can be. Quieter tones are left alone, even if they grow: the beep of an
 * answering machine does too, and taking it out made the voice after it dull.
 */
private class ToneFinder {
    private var above = true
    private var count = 0
    private var crossings = 0
    private var power = 0.0
    private var slices = 0
    private var lowest = 0
    private var highest = 0
    private var total = 0

    /** The tone's height, once it is sure to be a howl. */
    fun hear(sample: Double): Double? {
        val wasAbove = above
        above = sample >= 0
        if (above != wasAbove) crossings++
        power += sample * sample
        if (++count < SLICE) return null
        val found = slice()
        count = 0; crossings = 0; power = 0.0
        return found
    }

    private fun slice(): Double? {
        if (power / SLICE < TOP) { slices = 0; return null }
        if (slices == 0) { lowest = crossings; highest = crossings; total = 0 }
        lowest = minOf(lowest, crossings)
        highest = maxOf(highest, crossings)
        total += crossings
        slices++
        // A loud voice changes its height, a howl hardly does.
        if (highest - lowest > 2 + lowest / 5) { slices = 0; return null }
        return if (slices >= SURE) total * CALL_RATE / (2.0 * slices * SLICE) else null
    }

    private companion object {
        /** 32 ms. */
        const val SLICE = CALL_RATE * 32 / 1_000
        /** 7 dB below the loudest there can be: no voice is so loud for so long. */
        const val TOP = 14_000.0 * 14_000.0
        /** About 0.3 s. */
        const val SURE = 9
    }
}

/** Takes one tone out while it lasts, then only lowers it. */
private class ToneFilter {
    private var hz = 0.0
    private var on = false
    private var out = false
    private var share = 0.0
    private var taken = 0.0
    private var c = 0.0
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun near(tone: Double) = on && abs(tone - hz) < SAME_HZ

    fun start(tone: Double) {
        hz = tone
        c = 2 * cos(2 * PI * tone / CALL_RATE)
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
        on = true
        out = true
        taken = LOUD * 2
    }

    fun pass(x: Double): Double {
        if (!on) return x
        val y = SCALE * (x - c * x1 + x2) + WIDTH * c * y1 - WIDTH * WIDTH * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        val tone = x - y
        taken += (tone * tone - taken) * 0.0005
        if (out && taken < LOUD) out = false
        share += ((if (out) 1.0 else AFTER) - share) * 0.002
        return x - share * tone
    }

    private companion object {
        const val SAME_HZ = 100.0
        /** About 250 Hz wide. */
        const val WIDTH = 0.95
        const val SCALE = (1 + WIDTH * WIDTH) / 2
        /** 17 dB below the loudest: no part of a voice as narrow as this is so loud. */
        const val LOUD = 4_600.0 * 4_600.0
        /** Leaves 8 dB less of it. */
        const val AFTER = 0.6
    }
}
