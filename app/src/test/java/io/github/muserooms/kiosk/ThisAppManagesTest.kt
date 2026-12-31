package io.github.muserooms.kiosk

import android.app.Application
import android.app.admin.DevicePolicyManager
import android.os.UserManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** What the kiosk takes from the device, and that all of it comes back. */
@RunWith(RobolectricTestRunner::class)
class ThisAppManagesTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val policies = app.getSystemService(DevicePolicyManager::class.java)
    private val admin = DeviceOwner.admin(app)
    private val manager = ThisAppManages(app)

    private val users = app.getSystemService(UserManager::class.java)
    private fun restrictions() = users.userRestrictions.let { all -> all.keySet().filter { all.getBoolean(it) }.toSet() }

    @Test
    fun `nothing is held on a device the app does not manage`() {
        assertFalse(manager.manages)
        manager.hold()
        manager.letGo()
        manager.resign()
        assertFalse(manager.manages)
    }

    @Test
    fun `held, only the app and the system settings open, and the owner can still use ADB`() {
        shadowOf(policies).setDeviceOwner(admin)
        assertTrue(manager.manages)
        manager.hold()
        assertEquals(setOf(app.packageName, Kiosk.SETTINGS_PACKAGE), policies.getLockTaskPackages(admin).toSet())
        assertTrue(UserManager.DISALLOW_FACTORY_RESET in restrictions())
        assertTrue(UserManager.DISALLOW_SAFE_BOOT in restrictions())
        assertFalse("it would turn ADB off at once", UserManager.DISALLOW_DEBUGGING_FEATURES in restrictions())
    }

    @Test
    fun `let go, nothing of it stays`() {
        shadowOf(policies).setDeviceOwner(admin)
        manager.hold()
        manager.letGo()
        assertEquals(emptySet<String>(), restrictions())
        assertEquals(emptyList<String>(), policies.getLockTaskPackages(admin).toList())
        assertTrue("it still manages the device", manager.manages)
    }
}
