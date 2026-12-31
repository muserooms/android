package io.github.muserooms.kiosk

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Whether the app's screen may be locked, and is, as Android tells it. */
@RunWith(RobolectricTestRunner::class)
class ActivityScreenTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val screen = Kiosk.ActivityScreen(activity)

    /** Without that Android would ask whoever is there. */
    @Test
    fun `it may be locked once the device's manager says so`() {
        assertFalse(screen.mayLock)
        val policies = activity.getSystemService(DevicePolicyManager::class.java)
        shadowOf(policies).setDeviceOwner(DeviceOwner.admin(activity))
        policies.setLockTaskPackages(DeviceOwner.admin(activity), arrayOf(activity.packageName))
        assertTrue(screen.mayLock)
    }

    @Test
    fun `it tells whether it is locked`() {
        assertFalse(screen.locked)
        shadowOf(activity.getSystemService(ActivityManager::class.java)).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
        assertTrue(screen.locked)
    }

    @Test
    fun `the system's settings open from the app`() {
        assertTrue(Kiosk.openSystemSettings(activity))
        assertEquals(Settings.ACTION_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }
}
