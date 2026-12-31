package io.github.muserooms.screen

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The screen's size as Android tells it, and as the app's window turned out to be. */
@RunWith(RobolectricTestRunner::class)
class DisplayGeometryTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val told = readScreenGeometry(app)

    /** The other tests draw on the whole screen. */
    @After fun whole() { fitScreenGeometry(app, told.widthPx, told.heightPx) }

    private fun size(g: ScreenGeometry) = g.widthPx to g.heightPx

    @Test
    fun `the screen of the Echo Show 5 is read as it is`() {
        assertEquals(960 to 480, size(told))
        assertEquals(1f, told.scale, 0f)
    }

    /** Android tells of a phone's camera only after the start. */
    @Test
    fun `a window smaller than the screen is laid out anew, once, and stays so`() {
        assertTrue(fitScreenGeometry(app, 900, 480))
        assertEquals(900 to 480, size(ScreenGeometry.current))
        assertFalse(fitScreenGeometry(app, 900, 480))
        assertEquals("also when the screen is read again", 900 to 480, size(readScreenGeometry(app)))
    }

    @Test
    fun `a window that is no landscape yet changes nothing`() {
        assertFalse(fitScreenGeometry(app, 480, 960))
        assertFalse(fitScreenGeometry(app, 0, 0))
        assertEquals(960 to 480, size(ScreenGeometry.current))
    }
}
