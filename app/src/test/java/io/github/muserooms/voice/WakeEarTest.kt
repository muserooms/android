package io.github.muserooms.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WakeEarTest {
    /** While the owner's word cannot be read, the device still works, but wakes for nobody. */
    @Test
    fun `the deaf ear hears nothing, however loud`() {
        DeafEar.use { ear ->
            ear.reset()
            repeat(50) { assertFalse(ear.feed(ShortArray(960) { i -> if (i % 2 == 0) 30_000 else -30_000 }, 960)) }
            assertEquals(0f, ear.takePeakScore())
        }
    }
}
