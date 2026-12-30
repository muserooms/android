package io.github.muserooms.ui

import io.github.muserooms.screen.ScreenGeometry
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StandbyClockTest {
    @Test fun defaultsShowHoursAndMinutes() {
        val clock = StandbyClock()
        assertTrue(clock.enabled)
        assertEquals(60, clock.size)
        assertEquals("00:04", clock.time(LocalDateTime.of(2026, 1, 1, 0, 4, 9)))
        assertEquals(60_000L, clock.delayMillis(0))
        assertEquals(750L, clock.delayMillis(59_250))
    }

    @Test fun secondsUseWallClockBoundariesInBothSizes() {
        val now = LocalDateTime.of(2026, 1, 1, 23, 59, 9)
        for (large in listOf(false, true)) {
            val clock = StandbyClock(seconds = true, large = large)
            assertEquals("23:59:09", clock.time(now))
            assertEquals("00:00:00", clock.time(now.plusSeconds(51)))
            assertEquals(1000L, clock.delayMillis(5000))
            assertEquals(750L, clock.delayMillis(5250))
        }
    }

    @Test fun largeClockAndDateFitAboveCardAndClearCentre() {
        val clock = StandbyClock(large = true, seconds = true)
        assertEquals(96, clock.size)
        for (geo in listOf(ScreenGeometry.ECHO_SHOW_5, ScreenGeometry(2400, 1080))) {
            assertTrue(clock.top + clock.height <= clock.dateTop)
            assertTrue(clock.dateTop + 32 + 3 < geo.widgetBox(false).y)
            for (start in listOf(30, 100)) {
                assertTrue(start + clock.width(geo, start, false) + 3 < geo.designW / 2 - geo.characterHalf / geo.scale)
                assertEquals(geo.widgetBox(false).right, start + clock.width(geo, start, true))
            }
        }
    }
}
