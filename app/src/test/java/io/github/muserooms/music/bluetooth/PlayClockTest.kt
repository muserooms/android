package io.github.muserooms.music.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayClockTest {
    private val clock = PlayClock()

    @Test fun normalPlaybackIsShownAsReported() {
        assertEquals(PlayClock.Reading(1_000, 500, 1f), clock.report(1_000, 500, 1f, fast = false))
        assertEquals(PlayClock.Reading(3_000, 2_500, 1f), clock.report(3_000, 2_500, 1f, fast = false))
        assertEquals(PlayClock.Reading(3_100, 2_600, 0f), clock.report(3_100, 2_600, 0f, fast = false))
    }

    @Test fun fastPlaybackMovesAtTwiceTheSpeedNotAndroidsThree() {
        assertEquals(PlayClock.Reading(105, 1_000, 2f), clock.report(105, 1_000, 3f, fast = true))
        // Android's own sum at 3x, then normal speed: still our time.
        assertEquals(PlayClock.Reading(8_105, 5_000, 1f), clock.report(12_105, 5_000, 1f, fast = false))
        // The phone's own position is taken as it is.
        assertEquals(PlayClock.Reading(8_300, 5_140, 1f), clock.report(8_300, 5_140, 1f, fast = false))
    }

    @Test fun learnsTheSpeedFromThePhonesOwnPositions() {
        clock.report(0, 0, 3f, fast = true)
        assertEquals(1.5f, clock.report(30_200, 20_000, 3f, fast = true).speed)
    }

    @Test fun learnsAcrossTheChangeBackToNormalSpeed() {
        clock.report(0, 0, 3f, fast = true)
        clock.report(60_000, 20_000, 1f, fast = false)
        clock.report(30_140, 20_140, 1f, fast = false)
        assertEquals(1.5f, clock.report(90_000, 30_000, 3f, fast = true).speed)
    }

    @Test fun aJumpOrANewTrackIsNotASpeed() {
        clock.report(100_000, 0, 3f, fast = true)
        assertEquals(PlayClock.Reading(0, 20_000, 2f), clock.report(0, 20_000, 3f, fast = true))
        assertEquals(PlayClock.Reading(200_000, 40_000, 2f), clock.report(200_000, 40_000, 3f, fast = true))
    }

    @Test fun startsAfreshAfterReset() {
        clock.report(0, 0, 3f, fast = true)
        clock.reset()
        assertEquals(PlayClock.Reading(60_000, 20_000, 2f), clock.report(60_000, 20_000, 3f, fast = true))
    }
}
