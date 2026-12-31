package io.github.muserooms.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfileTest {
    /** A model gets values of its own only once they were tried on it. */
    @Test
    fun `a model that is not listed is as every other one`() {
        for (name in listOf("checkers", "cronos", "crown", "", null)) assertEquals("$name", DeviceProfile(), DeviceProfile.of(name))
        with(DeviceProfile()) {
            assertEquals(1f, screen.size)
            assertEquals(null, mic.stereo)
            assertFalse(voice.keepsCallVolume)
            assertEquals(100, voice.percent)
        }
    }

    @Test
    fun `the Echo Show 8 of the 2nd generation has its own sound, and the usual screen`() {
        val athena = DeviceProfile.of("ATHENA")
        assertNotNull(athena.mic.stereo)
        assertTrue(athena.voice.keepsCallVolume)
        assertEquals("as the owner of one found it right", 25, athena.voice.percent)
        assertEquals(ScreenTuning(), athena.screen)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `nothing is drawn larger than fits`() { ScreenTuning(size = 1.2f) }
}
