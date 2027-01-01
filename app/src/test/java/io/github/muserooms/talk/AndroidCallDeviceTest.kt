package io.github.muserooms.talk

import android.app.Application
import android.content.Intent
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.base.AppScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowPowerManager

/** The screen during a conversation: it comes on, stays on, and is let go at the end. */
@RunWith(RobolectricTestRunner::class)
class AndroidCallDeviceTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val device = AndroidCallDevice(EarconPlayer { 1f }, CallVolume({ null })) { app }

    @Test
    fun `the screen stays on until the conversation lets go, also when it does so twice`() {
        val letGo = device.keepAwake()
        val screen = ShadowPowerManager.getLatestWakeLock()
        assertTrue(screen.isHeld)
        letGo()
        assertFalse(screen.isHeld)
        letGo()
        assertFalse(screen.isHeld)
    }

    @Test
    fun `a conversation wakes the screen and shows the app as it is`() {
        device.wakeDisplayAndBringToFront()
        assertNotNull(ShadowPowerManager.getLatestWakeLock())
        val shown = shadowOf(app).nextStartedActivity
        assertEquals(AppScreen.component(app), shown.component)
        val wanted = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        assertEquals("no second one is made", wanted, shown.flags and wanted)
    }

    @Test
    fun `before the app is ready nothing is held`() {
        ShadowPowerManager.clearWakeLocks()
        val early = AndroidCallDevice(EarconPlayer { 1f }, CallVolume({ null })) { null }
        early.wakeDisplayAndBringToFront()
        early.keepAwake()()
        assertNull(ShadowPowerManager.getLatestWakeLock())
    }

    @Test
    fun `the microphone waits out the start sound`() {
        assertTrue(device.startSoundMs() >= 340L)
    }
}
