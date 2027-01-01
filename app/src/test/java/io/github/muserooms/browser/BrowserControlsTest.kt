package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserControlsTest {
    @Test fun museTakesTheBrowserWhenItActs() {
        BrowserControls.takeOver()
        BrowserControls.reset()
        assertTrue("on when it opens", BrowserControls.allowed.value)
        assertEquals(BrowserControls.Control.PERSON, BrowserControls.control.value)
        BrowserControls.museActs(now = 1_000L)
        assertEquals(BrowserControls.Control.MUSE, BrowserControls.control.value)
        // Idle for a while: the person may use it again.
        BrowserControls.checkIdle(now = 1_000L + BrowserControls.MUSE_IDLE_MS - 1)
        assertEquals(BrowserControls.Control.MUSE, BrowserControls.control.value)
        BrowserControls.checkIdle(now = 1_000L + BrowserControls.MUSE_IDLE_MS)
        assertEquals(BrowserControls.Control.PERSON, BrowserControls.control.value)
    }

    @Test fun takingOverRefusesMuseUntilHandedBack() {
        BrowserControls.reset()
        BrowserControls.museActs(now = 1L)
        BrowserControls.takeOver()
        assertEquals(BrowserControls.Control.PERSON, BrowserControls.control.value)
        val refused = runCatching { BrowserControls.museActs(now = 2L) }.exceptionOrNull() as? CommandFailure
        assertEquals("person_in_control", refused?.code)
        // Another page is refused too, or Muse could get past the switch with it.
        assertTrue(runCatching { BrowserControls.checkAllowed() }.isFailure)
        BrowserControls.handToMuse()
        assertEquals("the page is the person's until Muse acts", BrowserControls.Control.PERSON, BrowserControls.control.value)
        BrowserControls.museActs(now = 4L)
        assertEquals(BrowserControls.Control.MUSE, BrowserControls.control.value)
    }
}
