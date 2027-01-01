package io.github.muserooms.phone.nearby

import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkOutcome
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.ServiceEvent
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** "Talk only while my phone is connected", through the service the screen uses. */
class PhoneGateServiceTest {
    private val runtime = MuseRoomsRuntime
    private val dir = Files.createTempDirectory("phone-gate").toFile()
    private val store = GadgetStateStore(dir)
    private val pairing = SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc")
    private val phone = BondedPhone("AA:BB:CC:DD:EE:01", "Test phone")
    private val state get() = runtime.state.value

    @Before fun paired() {
        store.saveNewPairing(pairing)
        runtime.attachStoreForTest(store, dir, initialState = MuseRoomsUiState())
        runtime.refreshStateFromDisk()
        assertTrue(state.isPaired)
        // No control link in a unit test: the VM does not answer, and a call may wake it, so talk is not
        // refused for the link and only the phone gate decides.
        runtime.link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.UNREACHABLE))
        runtime.setPhoneRequired(true)
    }

    @After fun detach() {
        runtime.setPhone(null)
        runtime.setPhoneRequired(false)
        runtime.attachStoreForTest(null, initialState = MuseRoomsUiState())
        dir.deleteRecursively()
    }

    @Test fun withoutAPhoneTheGateStaysOpen() {
        assertEquals("", state.phoneName)
        // The call gets past the gate and stops at the next check (no microphone in a unit test).
        assertFalse(runtime.startVoiceCall())
        assertEquals("Microphone permission is not granted", state.errorMessage)
    }

    @Test fun aChosenPhoneThatIsAwayBlocksTalkQuietly() {
        runtime.setPhone(phone)
        assertEquals("Test phone", state.phoneName)
        assertFalse(state.phoneConnected)
        assertFalse(runtime.startVoiceCall())
        assertEquals(CallPhase.IDLE, state.callPhase)
        // Blocked before any other check: no error is shown, the standby notice explains it.
        assertEquals("", state.errorMessage)
    }

    @Test fun aPhoneCallRefusesTalkUntilItIsOver() {
        runtime.setPhoneRequired(false)
        runtime.onPhoneCalls(PhoneCalls(PhoneCaller("090-1234-5678")))
        assertFalse(runtime.startVoiceCall())
        // Answered: what is said on the phone must not reach Muse either.
        runtime.onPhoneCalls(PhoneCalls(talking = true))
        assertFalse(runtime.startVoiceCall())
        assertEquals("", state.errorMessage)
        runtime.onPhoneCalls(PhoneCalls())
        // Past the phone check, the call stops at the next one (no microphone in a unit test).
        assertFalse(runtime.startVoiceCall())
        assertEquals("Microphone permission is not granted", state.errorMessage)
    }

    @Test fun theSwitchOffLetsTalkAndKeepsTheDevice() {
        runtime.setPhone(phone)
        runtime.setPhoneRequired(false)
        assertFalse(state.phoneRequired)
        assertEquals("Test phone", state.phoneName)
        // Past the gate: it stops at the microphone check instead.
        assertFalse(runtime.startVoiceCall())
        assertEquals("Microphone permission is not granted", state.errorMessage)
    }

    @Test fun thePhoneConnectingOpensTheGateAndLeavingClosesIt() {
        runtime.setPhone(phone)
        runtime.onPhoneConnection(phone.address.lowercase(), true)
        assertTrue(state.phoneConnected)
        assertFalse(runtime.startVoiceCall())
        assertEquals("Microphone permission is not granted", state.errorMessage)

        runtime.onPhoneConnection(phone.address, false)
        assertFalse(state.phoneConnected)
        assertEquals(CallPhase.IDLE, state.callPhase)
    }

    @Test fun otherDevicesAndBluetoothOffAreHandled() {
        runtime.setPhone(phone)
        runtime.onPhoneConnection("AA:BB:CC:DD:EE:99", true)
        assertFalse(state.phoneConnected)
        runtime.onPhoneConnection(phone.address, true)
        runtime.onPhoneConnection(null, false)
        assertFalse(state.phoneConnected)
    }

    @Test fun clearingThePhoneOpensTheGate() {
        runtime.setPhone(phone)
        runtime.setPhone(null)
        assertEquals("", state.phoneName)
        assertFalse(runtime.startVoiceCall())
        assertEquals("Microphone permission is not granted", state.errorMessage)
    }
}
