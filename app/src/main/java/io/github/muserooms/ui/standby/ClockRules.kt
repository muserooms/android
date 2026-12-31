package io.github.muserooms.ui.standby

import io.github.muserooms.screen.Box
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.chromeInkDark

/** A little more room between the Muse mark and the time than [ScreenGeometry.MARK_ROOM] keeps. */
private const val CLOCK_AFTER_MARK = 8
private const val DATE_W = 300
internal const val DATE_H = 32

/** Where the time and the date stand, in design units; mirrored when they are on the [right]. */
internal class ClockPlace(private val geo: ScreenGeometry, private val right: Boolean) {
    // The Muse mark always holds the top left, so on the left the clock starts after it.
    private val inset = if (right) 0 else ScreenGeometry.MARK_ROOM + CLOCK_AFTER_MARK

    val time: Box get() = side(Box(30 + inset, 16, 300, 70))
    val dateUnderTime: Box get() = side(Box(34 + inset, 84, DATE_W, DATE_H))

    /** Beside the time, its end on the widget card's inner edge; [top] puts it on the time's line. */
    fun dateBesideTime(top: Int): Box = side(Box(geo.leftPaneX + geo.paneW - DATE_W, top, DATE_W, DATE_H))

    private fun side(box: Box) = if (right) box.mirrored(geo.designW) else box
}

/**
 * The ink of the clock. Over a bright part of the scene it turns a deep ink with a faint white halo;
 * over a dark part it is white with a soft shadow. No panel behind it, as on a phone's
 * lock screen. Re-read every few seconds, with a margin so it does not flicker.
 */
internal class ClockInk {
    /** Deep ink, not white. */
    var dark = false
    private var sceneKey = Long.MIN_VALUE
    private var freshUntil = 0L

    /**
     * Whether the clock should be deep ink at [now] (elapsedRealtime; [wallMs] is the time of day) over
     * the scene [key]. [luma] reads the scene's brightness where the clock stands now, 0 to 1; null when it cannot be read.
     */
    fun over(key: Long, now: Long, wallMs: Long, luma: () -> Float?): Boolean {
        // A new room behind: decide afresh every second for a few seconds (its first frames may
        // still be coming), from that room alone, not from the colour the last room left.
        if (key != sceneKey) { sceneKey = key; freshUntil = now + FRESH_MS }
        val fresh = now < freshUntil
        if (!fresh && wallMs / 1000 % 3 != 0L) return dark
        // Deep ink only on a really bright wall (like the empty white room); white reads well elsewhere.
        return chromeInkDark(luma() ?: return false, fresh, dark)
    }

    private companion object {
        const val FRESH_MS = 3_000L
    }
}

/** Nudges the clock and what stands with it by a few pixels each minute, so nothing burns in. */
internal class ClockDrift {
    private var at = 0
    /** The minute of the last move: a second look within the same second does not move it again. */
    private var movedAt = -1L

    /** Where to go now, sideways and down from its place, or null to stay. Called every second with the time of day. */
    fun next(wallMs: Long): Pair<Float, Float>? {
        val minute = wallMs / 60_000
        if (wallMs / 1000 % 60 != 0L || minute == movedAt) return null
        movedAt = minute
        at = (at + 1) % SHIFTS.size
        return SHIFTS[at]
    }

    private companion object {
        val SHIFTS = listOf(0f to 0f, 3f to -2f, -2f to 3f, 2f to 2f, -3f to -3f)
    }
}
