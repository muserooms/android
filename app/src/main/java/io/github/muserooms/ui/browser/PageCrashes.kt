package io.github.muserooms.ui.browser

/**
 * A page's renderer went away, for example because memory ran out. All pages share one, so each of them hears of it. Says how
 * long to wait before showing them again: a page that brings it down each time must not do so once a second.
 */
internal class PageCrashes {
    private var last = Long.MIN_VALUE / 2
    private var inARow = 0

    /** [now] on the clock; the wait in ms. */
    fun waitMs(now: Long): Long {
        val since = now - last
        // The other pages of the same renderer.
        if (since >= SAME_MS) {
            inARow = if (since > CALM_MS) 1 else inARow + 1
            last = now
        }
        return (FIRST_MS shl (2 * (inARow - 1)).coerceAtMost(20)).coerceAtMost(LONGEST_MS)
    }

    companion object {
        private const val SAME_MS = 500L
        const val FIRST_MS = 2_000L
        const val LONGEST_MS = 10 * 60_000L
        /** After so long without one, the next counts as the first. */
        const val CALM_MS = 30 * 60_000L
    }
}
