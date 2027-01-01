package io.github.muserooms.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallVolumeTest {
    private val volume = CallVolume({ null })

    @Test fun musicGoesDownToAThirdButNotSilent() {
        assertEquals(5, CallVolume.duckedIndex(15))
        assertEquals(3, CallVolume.duckedIndex(8))
        assertEquals(1, CallVolume.duckedIndex(2))
        assertEquals(1, CallVolume.duckedIndex(1))
        assertEquals(0, CallVolume.duckedIndex(0))
    }

    /** The Echo Show 5's speaker: 15 levels of music, and the voice's loudness that goes with each. */
    @Test fun musicGoesWellUnderTheVoice() {
        val music = listOf(-96f, -52.6f, -46.3f, -40f, -36.2f, -32.3f, -28.5f, -24.7f, -20.8f, -17.5f, -14.2f, -11.3f, -8.5f, -5.7f, -2.8f, 0f)
        // A share alone left 9 dB here.
        assertEquals(1, CallVolume.duckedIndex(5, -37.1f, music))
        assertEquals(2, CallVolume.duckedIndex(8, -22.8f, music))
        // Loud music goes down as far as before, not less.
        assertEquals(5, CallVolume.duckedIndex(15, 0f, music))
        assertEquals(4, CallVolume.duckedIndex(10, -10.6f, music))
        // Never silent, even where the lowest level is not far enough down.
        assertEquals(1, CallVolume.duckedIndex(2, -37.1f, music))
        assertEquals(0, CallVolume.duckedIndex(0, -58f, music))
        // Loudness unknown: the share alone.
        assertEquals(3, CallVolume.duckedIndex(8, null, music))
        assertEquals(3, CallVolume.duckedIndex(8, -22.8f, List(16) { null }))
    }

    @Test fun restartBringsTheMusicBackOnlyIfUntouched() {
        assertEquals(12, CallVolume.recoveredIndex(current = 4, saved = 12, duckedTo = 4))
        // Someone set another level meanwhile: kept.
        assertEquals(null, CallVolume.recoveredIndex(current = 9, saved = 12, duckedTo = 4))
        assertEquals(null, CallVolume.recoveredIndex(current = 4, saved = -1, duckedTo = 4))
    }

    @Test fun selfChangeIsShort() {
        assertFalse(volume.selfChange(now = Long.MAX_VALUE / 2))
        assertTrue(!volume.ducked)
    }
}
