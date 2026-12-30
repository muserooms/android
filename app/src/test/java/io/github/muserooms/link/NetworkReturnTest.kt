package io.github.muserooms.link

import io.github.muserooms.base.AppTexts
import io.github.muserooms.muse.protocol.WaitReason
import io.github.muserooms.service.CallPhase
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the network's return cuts a wait of the link short. */
class NetworkReturnTest {
    private class Link : NetworkReturn.Link {
        override var waiting = true
        var retries = 0
        override fun retryNow() { retries++ }
    }

    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true))
    private val link = Link()
    private var now = 100_000L
    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val network = NetworkReturn(scope, state, AppTexts { null }, { null }, link) { now }

    @Test fun itsReturnConnectsAtOnce() {
        network.changed(true)
        assertEquals(1, link.retries)
        assertTrue(state.value.networkUp)
        assertFalse(network.kickPending)
    }

    @Test fun onlyTheStepToTheInternetCounts() {
        network.changed(false)
        assertEquals(0, link.retries)
        network.changed(true)
        now += 60_000
        network.changed(true)
        assertEquals(1, link.retries)
        network.lost()
        assertFalse(state.value.networkUp)
        network.changed(true)
        assertEquals(2, link.retries)
    }

    @Test fun aCallIsNotDisturbed() {
        state.update { it.copy(callPhase = CallPhase.LISTENING) }
        network.changed(true)
        assertEquals(0, link.retries)
        assertTrue(network.kickPending)
        state.update { it.copy(callPhase = CallPhase.IDLE) }
        network.tryKick()
        assertEquals(1, link.retries)
    }

    @Test fun aNetworkThatComesAndGoesIsTriedOnceInTenSeconds() {
        network.changed(true)
        network.lost()
        now += 9_999
        network.changed(true)
        assertEquals(1, link.retries)
        assertTrue(network.kickPending)
        now += 1
        network.tryKick()
        assertEquals(2, link.retries)
    }

    @Test fun beforeTheServiceWaitsItIsKeptForTheWait() = runBlocking {
        link.waiting = false
        network.changed(true)
        assertTrue(network.kickPending)
        link.waiting = true
        network.serviceWaits(WaitReason.VM_RESTING)
        assertEquals(0, scope.coroutineContext.job.children.count())
        network.serviceWaits(WaitReason.RETRY)
        scope.coroutineContext.job.children.toList().joinAll()
        assertEquals(1, link.retries)
    }

    @Test fun itIsNotKeptForever() {
        link.waiting = false
        network.changed(true)
        link.waiting = true
        now += 120_001
        network.tryKick()
        assertEquals(0, link.retries)
        assertFalse(network.kickPending)
    }

    @Test fun losingTheNetworkAgainDropsIt() {
        link.waiting = false
        network.changed(true)
        network.lost()
        assertFalse(network.kickPending)
    }

    @Test fun itIsDroppedWhenThereIsNothingToConnect() {
        val states = listOf(
            MuseRoomsUiState(),
            MuseRoomsUiState(isPaired = true, linkConnected = true),
            MuseRoomsUiState(isPaired = true, suspendedVmId = "vm"),
            MuseRoomsUiState(isPaired = true, errorSeverity = ErrorSeverity.AUTH_REQUIRED),
        )
        for (s in states) {
            network.lost()
            state.value = s
            network.changed(true)
            assertFalse(network.kickPending)
        }
        assertEquals(0, link.retries)
    }

    @Test fun onlyItsOwnWarningIsCleared() {
        state.update { it.copy(errorSeverity = ErrorSeverity.NETWORK_WARNING, errorMessage = "The wake word is paused") }
        network.clearWarning()
        assertEquals("The wake word is paused", state.value.errorMessage)
        state.update { it.copy(errorMessage = "Wi-Fi is disconnected") }
        network.clearWarning()
        assertEquals("", state.value.errorMessage)
        assertEquals(ErrorSeverity.NONE, state.value.errorSeverity)
    }

    @Test fun withoutTheAppThereIsNoNetwork() = assertFalse(network.isOnline())
}
