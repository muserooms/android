package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserControlsTest {
    private val browser = BrowserControls()

    @Test fun museTakesTheBrowserWhenItActs() {
        browser.takeOver()
        browser.reset()
        assertTrue("on when it opens", browser.allowed.value)
        assertEquals(BrowserControls.Control.PERSON, browser.control.value)
        browser.museActs(now = 1_000L)
        assertEquals(BrowserControls.Control.MUSE, browser.control.value)
        // Idle for a while: the person may use it again.
        browser.checkIdle(now = 1_000L + BrowserControls.MUSE_IDLE_MS - 1)
        assertEquals(BrowserControls.Control.MUSE, browser.control.value)
        browser.checkIdle(now = 1_000L + BrowserControls.MUSE_IDLE_MS)
        assertEquals(BrowserControls.Control.PERSON, browser.control.value)
    }

    @Test fun takingOverRefusesMuseUntilHandedBack() {
        browser.reset()
        browser.museActs(now = 1L)
        browser.takeOver()
        assertEquals(BrowserControls.Control.PERSON, browser.control.value)
        val refused = runCatching { browser.museActs(now = 2L) }.exceptionOrNull() as? CommandFailure
        assertEquals("person_in_control", refused?.code)
        // Another page is refused too, or Muse could get past the switch with it.
        assertTrue(runCatching { browser.checkAllowed() }.isFailure)
        browser.handToMuse()
        assertEquals("the page is the person's until Muse acts", BrowserControls.Control.PERSON, browser.control.value)
        browser.museActs(now = 4L)
        assertEquals(BrowserControls.Control.MUSE, browser.control.value)
    }
}
