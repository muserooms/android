package io.github.muserooms.service

import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkOutcome
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.ServiceEvent
import io.github.muserooms.muse.protocol.ServicePolicy
import io.github.muserooms.muse.protocol.WaitReason
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.nio.file.Files

/** How the SDK's GadgetService events show on screen. */
class ServiceEventsTest {
    private val runtime = MuseRoomsRuntime
    private val dir = Files.createTempDirectory("service-events").toFile()
    private val store = GadgetStateStore(dir)
    private val pairing = SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc")
    private val state get() = runtime.state.value

    @Before fun paired() {
        store.saveNewPairing(pairing)
        runtime.attachStoreForTest(store, dir, initialState = MuseRoomsUiState())
        runtime.refreshStateFromDisk()
        assertTrue(state.isPaired)
    }

    @After fun detach() {
        runtime.attachStoreForTest(null, initialState = MuseRoomsUiState())
        dir.deleteRecursively()
    }

    @Test fun offlineWaitWarnsAndTheNextLookupClearsIt() {
        runtime.link.onServiceEvent(ServiceEvent.Waiting(4_000, WaitReason.OFFLINE))
        assertEquals(ErrorSeverity.NETWORK_WARNING, state.errorSeverity)
        assertEquals("Wi-Fi is disconnected", state.errorMessage)
        assertFalse(state.linkConnected)

        runtime.link.onServiceEvent(ServiceEvent.VmChosen("vm", suspended = false))
        assertEquals(ErrorSeverity.NONE, state.errorSeverity)
        assertEquals("", state.errorMessage)
    }

    @Test fun tokenWaitSaysTheRefreshIsPending() {
        runtime.link.onServiceEvent(ServiceEvent.Waiting(300_000, WaitReason.TOKEN))
        assertEquals(ErrorSeverity.NETWORK_WARNING, state.errorSeverity)
        assertEquals("Waiting to refresh auth", state.linkStatusText)
    }

    @Test fun plainRetriesLeaveTheScreenAlone() {
        val before = state
        runtime.link.onServiceEvent(ServiceEvent.Waiting(2_000, WaitReason.RETRY))
        assertEquals(before, state)
    }

    @Test fun aVmThatDoesNotAnswerStaysGreyButLetsTalk() {
        assertTrue(state.linkBlocksTalk)
        runtime.link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.UNREACHABLE))
        // A conversation may wake it.
        assertFalse(state.linkBlocksTalk)
        assertTrue(state.linkDown)
        assertTrue(state.linkConnecting)
        runtime.link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.CLOSED))
        assertTrue(state.linkBlocksTalk)
    }

    @Test fun theLinkKeepsTheOfficialPolicyBesidesTheNetwork() {
        val online = { true }
        assertEquals(ServicePolicy(isNetworkAvailable = online), runtime.linkPolicy.copy(isNetworkAvailable = online))
        assertFalse("no network in this test", runtime.linkPolicy.isNetworkAvailable())
    }

    @Test fun talkIsRefusedWhileMuseCannotBeReached() {
        assertTrue(state.linkBlocksTalk)
        assertTrue(state.linkConnecting)
        assertFalse(runtime.startVoiceCall())
        // Refused before any other check: no microphone message, no setup screen.
        assertEquals("", state.errorMessage)
        assertEquals(null, state.setupOverrideStep)
    }

    @Test fun anUnpairFromMuseTakesTheDeviceBackToSetup() {
        // The service has already marked and removed the pairing when it reports the outcome.
        store.reject(pairing)
        runtime.link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.UNPAIRED))
        assertFalse(state.isPaired)
        assertEquals(ErrorSeverity.AUTH_REQUIRED, state.errorSeverity)
        assertEquals("Unpaired from Muse", state.errorMessage)

        // The service keeps reporting Unpaired while it waits; that changes nothing more.
        val after = state
        runtime.link.onServiceEvent(ServiceEvent.Unpaired)
        assertEquals(after, state)
    }

    @Test fun aRefusedTokenAsksToPairAgain() {
        store.unpair()
        runtime.link.onServiceEvent(ServiceEvent.TokenRefused(interruptedRotation = false))
        assertFalse(state.isPaired)
        assertEquals("Device token rejected. Please pair again.", state.errorMessage)
    }

    @Test fun aClosedLinkSaysReconnectingWhileStillPaired() {
        runtime.link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.CLOSED))
        assertTrue(state.isPaired)
        assertFalse(state.linkConnected)
        assertTrue(state.linkStatusText.contains("reconnecting"))
    }
}
