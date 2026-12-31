package io.github.muserooms.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class PageCrashesTest {
    private val crashes = PageCrashes()

    @Test fun thePagesOfOneRendererCountOnce() {
        assertEquals(PageCrashes.FIRST_MS, crashes.wait(1_000))
        assertEquals(PageCrashes.FIRST_MS, crashes.wait(1_010))
    }

    @Test fun aPageThatAlwaysCrashesIsTriedLessAndLess() {
        var now = 0L
        val waits = List(20) { crashes.wait(now).also { w -> now += w + 1_000 } }
        assertEquals(listOf(2_000L, 8_000L, 32_000L, 128_000L), waits.take(4))
        assertEquals(PageCrashes.LONGEST_MS, waits.last())
        assertEquals(PageCrashes.FIRST_MS, crashes.wait(now + PageCrashes.CALM_MS + 1))
    }
}
