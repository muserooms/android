package io.github.muserooms.music.bluetooth

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the phone's music is, also while it plays at another speed.
 *
 * A phone playing at 1.5x or 2x reports fast forward, without the speed, and seldom its position. Android then
 * moves the position on at 3x by itself, so most of what it reports is its own sum. Here those sums are told from
 * the phone's own positions, and the time moves at the speed measured between two of the phone's own positions:
 * 2x until one is measured.
 *
 * Times are elapsedRealtime ms. Not thread safe: used from one thread.
 */
class PlayClock {
    /** [positionMs] at [at], moving at [speed]. */
    data class Reading(val positionMs: Long, val at: Long, val speed: Float)

    private var raw: Reading? = null
    private var shown: Reading? = null
    /** The phone's own last position, and how long it has played since, fast and otherwise. */
    private var ownMs = 0L
    private var fastMs = 0L
    private var normalMs = 0L
    private var wasFast = false
    private var fastSpeed = DEFAULT_SPEED

    /** Takes what Android reports, and gives what to show. [fast]: the phone says fast forward. */
    fun report(positionMs: Long, at: Long, speed: Float, fast: Boolean): Reading {
        val before = raw
        val last = shown
        val passed = if (before == null) 0L else (at - before.at).coerceAtLeast(0L)
        if (before != null) {
            if (wasFast) fastMs += passed else normalMs += (passed * before.speed).toLong()
        }
        val androidsOwn = before != null && last != null &&
            abs(positionMs - (before.positionMs + (passed * before.speed).toLong())) <= SAME_MS
        val position = if (androidsOwn) {
            last!!.positionMs + (passed * last.speed).toLong()
        } else {
            measure(positionMs)
            ownMs = positionMs; fastMs = 0L; normalMs = 0L
            positionMs
        }
        raw = Reading(positionMs, at, speed)
        wasFast = fast
        return Reading(position, at, if (fast) fastSpeed else speed).also { shown = it }
    }

    /** The phone's session is gone: the next report starts afresh. The measured speed stays. */
    fun reset() {
        raw = null; shown = null; wasFast = false
        fastMs = 0L; normalMs = 0L
    }

    /** Players offer speeds in quarter steps; anything else was a jump to another place. */
    private fun measure(positionMs: Long) {
        if (fastMs < MEASURE_MS) return
        val measured = (positionMs - ownMs - normalMs).toFloat() / fastMs
        val step = (measured * 4f).roundToInt() / 4f
        if (step in 1.25f..3f && abs(measured - step) <= 0.08f) fastSpeed = step
    }

    private companion object {
        const val DEFAULT_SPEED = 2f
        /** How close a report is to Android's own sum to be taken for it. */
        const val SAME_MS = 20L
        /** The shortest fast stretch to measure a speed from; the phone's reports come up to 0.2 s late. */
        const val MEASURE_MS = 10_000L
    }
}
