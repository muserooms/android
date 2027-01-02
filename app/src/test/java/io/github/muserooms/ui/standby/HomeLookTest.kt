package io.github.muserooms.ui.standby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeLookTest {
    private val look = HomeLook()

    @Test fun `the widget flipped to waits for its side, and a new look begins with the first`() {
        look.turn(HomeLook.Place.LEFT)
        look.flipTo("weather")
        look.turn(HomeLook.Place.USUAL)
        assertEquals("weather", look.pick)
        look.turnAnew(HomeLook.Place.LEFT)
        assertNull(look.pick)
        assertEquals(HomeLook.Place.LEFT, look.place)
    }
}
