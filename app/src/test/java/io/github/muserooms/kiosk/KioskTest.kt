package io.github.muserooms.kiosk

import io.github.muserooms.FakePrefs
import io.github.muserooms.base.AppScreen
import io.github.muserooms.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The screen is locked to the app only where the device is managed, and only while the kiosk is on. */
class KioskTest {
    private val did = mutableListOf<String>()
    private val prefs = FakePrefs()

    private inner class Manager(override var manages: Boolean = true) : DeviceManager {
        override fun hold() { did += "hold" }
        override fun letGo() { did += "let go" }
        override fun resign() { did += "resign"; if (failing) error("not allowed") }
    }

    private inner class Screen(override var mayLock: Boolean = true) : Kiosk.Screen {
        override var locked = false
        override fun lock() { did += "lock"; locked = true }
    }

    private var failing = false
    private val manager = Manager()
    private val screen = Screen()
    private fun kiosk() = Kiosk(prefs, manager) { did += "show" }

    @Test fun aManagedDeviceIsHeldOncePerStartAndLockedWheneverItIsNot() {
        val kiosk = kiosk()
        kiosk.enter(screen)
        kiosk.enter(screen)
        assertEquals(listOf("hold", "lock"), did)
        // Android let go of it, for example for the system's Settings.
        screen.locked = false
        kiosk.enter(screen)
        assertEquals(listOf("hold", "lock", "lock"), did)
    }

    @Test fun aPhoneIsLeftAlone() {
        manager.manages = false
        screen.mayLock = false
        val kiosk = kiosk()
        kiosk.enter(screen)
        assertTrue(kiosk.turnOn().startsWith("ERROR"))
        assertTrue(kiosk.turnOff().startsWith("ERROR"))
        assertEquals("OK: not device owner", kiosk.removeOwner())
        assertEquals(emptyList<String>(), did)
    }

    /** As with a manager in an app of its own: this one may lock the screen all the same. */
    @Test fun lockingNeedsAndroidsLeaveNotTheManagersRole() {
        manager.manages = false
        kiosk().enter(screen)
        assertEquals(listOf("lock"), did)
        did.clear()
        manager.manages = true
        kiosk().enter(Screen(mayLock = false))
        assertEquals("the person there would be asked", listOf("hold"), did)
    }

    @Test fun turnedOffItStaysOffAfterARestart() {
        assertTrue(kiosk().turnOff().startsWith("OK"))
        kiosk().enter(screen)
        assertEquals(listOf("let go"), did)
        did.clear()
        assertTrue(kiosk().turnOn().startsWith("OK"))
        assertEquals(listOf("hold", "show"), did)
        kiosk().enter(screen)
        assertTrue("lock" in did)
    }

    @Test fun givingTheDeviceUpLetsGoFirst() {
        assertEquals("OK: device owner removed", kiosk().removeOwner())
        assertEquals(listOf("let go", "resign"), did)
        failing = true
        assertEquals("ERROR: not allowed", kiosk().removeOwner())
        kiosk().enter(screen)
        assertTrue("lock" !in did)
    }

    @Test fun theScreenIsTheOneTheOthersBringUp() = assertEquals(MainActivity::class.java.name, AppScreen.CLASS)
}
