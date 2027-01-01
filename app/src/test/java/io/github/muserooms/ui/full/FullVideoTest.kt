package io.github.muserooms.ui.full

import org.junit.Assert.assertEquals
import org.junit.Test

class FullVideoTest {
    @Test
    fun `a video shows whole, whatever its shape`() {
        assertEquals(853 to 480, FullVideo.fitted(1920, 1080, 960, 480))
        assertEquals(270 to 480, FullVideo.fitted(1080, 1920, 960, 480))
        assertEquals("a small one grows", 960 to 411, FullVideo.fitted(420, 180, 960, 480))
    }
}
