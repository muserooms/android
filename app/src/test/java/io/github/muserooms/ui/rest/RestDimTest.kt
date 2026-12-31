package io.github.muserooms.ui.rest

import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.WindowManager
import io.github.muserooms.device.DeviceProfile
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.Fades
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The dark of a resting screen, and that the owner's brightness comes back. */
@RunWith(RobolectricTestRunner::class)
class RestDimTest {
    private val screen = OnScreen()
    private val window = screen.activity.window
    private val dim = RestDim(screen.activity, window, Fades()).also { screen.show(it.shade); screen.show(it.scrim) }

    @Test
    fun `it goes down to the model's own level and back to the owner's`() {
        dim.setLow(true)
        assertEquals(DeviceProfile.current.screen.restPercent / 100f, window.attributes.screenBrightness, 0.001f)
        assertEquals(View.VISIBLE, dim.scrim.visibility)
        dim.setLow(false)
        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, window.attributes.screenBrightness, 0f)
        assertEquals(View.GONE, dim.scrim.visibility)
    }

    @Test
    fun `the dark lets every touch through`() {
        dim.setLow(true)
        dim.setShade(resting = true, sleepClip = false)
        assertTrue(!dim.scrim.isClickable && !dim.shade.isClickable)
    }

    @Test
    fun `a sleeping clip stays easier to see than the room`() {
        fun darkness() = (dim.shade.background as ColorDrawable).alpha
        dim.setShade(resting = true, sleepClip = true)
        val clip = darkness()
        dim.setShade(resting = true, sleepClip = false)
        assertTrue(darkness() > clip)
        screen.pass(700)
        assertEquals(View.VISIBLE, dim.shade.visibility)
        dim.setShade(resting = false, sleepClip = false)
        screen.pass(700)
        assertEquals(View.GONE, dim.shade.visibility)
    }
}
