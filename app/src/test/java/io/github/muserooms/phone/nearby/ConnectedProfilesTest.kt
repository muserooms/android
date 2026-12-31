package io.github.muserooms.phone.nearby

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectedProfilesTest {
    private val sound = 11
    private val remote = 12
    private val phone = "AA:BB:CC:DD:EE:01"
    private val profiles = ConnectedProfiles()

    @Test fun aPhoneIsThereUntilItsLastProfileGoes() {
        assertTrue(profiles.update(phone, sound, true))
        assertTrue(profiles.update(phone.lowercase(), remote, true))
        assertTrue(profiles.update(phone, sound, false))
        assertFalse(profiles.update(phone.lowercase(), remote, false))
        // Said twice.
        assertFalse(profiles.update(phone, remote, false))
    }

    @Test fun anotherDeviceDoesNotStandInForIt() {
        profiles.update("AA:BB:CC:DD:EE:99", sound, true)
        assertFalse(profiles.update(phone, sound, false))
    }

    @Test fun aLinkThatDropsLeavesWhatIsStillUp() {
        profiles.update(phone, sound, true); profiles.update(phone, remote, true)
        // The notification reader's link went down; the music is still there.
        assertTrue(profiles.replace(phone, setOf(sound)))
        assertTrue(profiles.update(phone, remote, false))
        assertFalse(profiles.update(phone, sound, false))
        profiles.update(phone, sound, true)
        assertFalse(profiles.replace(phone.lowercase(), emptySet()))
        assertFalse(profiles.clear())
    }

    @Test fun bluetoothGoingAwayIsToldOnlyWhenSomethingWasThere() {
        assertFalse(profiles.clear())
        profiles.update(phone, sound, true)
        assertTrue(profiles.clear())
        assertFalse(profiles.clear())
        assertFalse(profiles.update(phone, remote, false))
    }
}
