package io.github.muserooms.link

import io.github.muserooms.base.AppTexts
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.Pauses
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The time in which a phone can pair with this device: it ends, and there is one at a time. */
class PairingWindowTest {
    private val steps = mutableListOf<String>()
    private val pauses = Pauses()
    private val state = MutableStateFlow(MuseRoomsUiState())

    private inner class Radio : PairingWindow.Radio {
        override var ready = true
        var problem: String? = null
        var servers = 0
        lateinit var events: PairingWindow.Events
        override fun newServer(events: PairingWindow.Events): PairingWindow.Server {
            this.events = events
            val number = ++servers
            return object : PairingWindow.Server {
                override fun start(timeoutSec: Int, force: Boolean): String {
                    problem?.let { error(it) }
                    steps += "start $number for $timeoutSec s" + if (force) ", paired or not" else ""
                    return "MuseGadgetABC123"
                }
                // As the SDK's server does.
                override fun stop() { steps += "stop $number"; events.closed("") }
            }
        }
    }

    private val radio = Radio()
    private val window = PairingWindow(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), state, AppTexts { null }, radio,
        object : PairingWindow.Owner {
            override fun committed() { steps += "committed" }
            override fun paired(ownerKey: String) { steps += "paired $ownerKey" }
        }, pauses::wait)

    @Test fun theTimeRunsDownOnTheScreenAndTheServerEndsIt() {
        window.open(3, force = false)
        assertEquals(listOf("start 1 for 3 s"), steps)
        assertEquals("MuseGadgetABC123", state.value.bleName)
        assertTrue(state.value.pairingWindowOpen)
        repeat(2) { pauses.pass() }
        assertEquals(1, state.value.pairingRemainingSec)
        pauses.pass()
        assertEquals(0, state.value.pairingRemainingSec)
        assertEquals("nothing counts on", emptyList<Long>(), pauses.now)
        radio.events.closed("Time is over")
        assertFalse(state.value.pairingWindowOpen)
        assertEquals("Time is over", state.value.pairingStatusText)
    }

    @Test fun aServerThatFailsMeanwhileClosesTheWindowAndSaysWhy() {
        window.open(600, force = false)
        radio.events.status("Advertising")
        assertEquals("Advertising", state.value.pairingStatusText)
        radio.events.closed("Bluetooth went off")
        assertFalse(state.value.pairingWindowOpen)
        assertEquals(0, state.value.pairingRemainingSec)
        assertEquals("Bluetooth went off", state.value.pairingStatusText)
        assertEquals(emptyList<Long>(), pauses.now)
    }

    @Test fun openingAnewStopsTheOneBefore() {
        window.open(600, force = false)
        window.open(60, force = true)
        assertEquals(listOf("start 1 for 600 s", "stop 1", "start 2 for 60 s, paired or not"), steps)
        assertTrue(state.value.pairingWindowOpen)
        assertEquals(60, state.value.pairingRemainingSec)
        assertEquals("one count", 1, pauses.now.size)
        window.stop()
        window.stop()
        assertEquals("stop 2", steps.last())
        assertEquals(4, steps.size)
        assertFalse(state.value.pairingWindowOpen)
    }

    @Test fun aServerThatCannotStartOpensNoWindow() {
        radio.problem = "Bluetooth must be enabled before pairing"
        window.open(600, force = false)
        assertFalse(state.value.pairingWindowOpen)
        assertEquals("BLE start error: Bluetooth must be enabled before pairing", state.value.pairingStatusText)
        assertEquals(emptyList<Long>(), pauses.now)
        radio.problem = null
        window.open(600, force = false)
        assertTrue(state.value.pairingWindowOpen)
    }

    @Test fun nothingOpensBeforeTheAppStarted() {
        radio.ready = false
        window.open(600, force = false)
        assertEquals(0, radio.servers)
        assertFalse(state.value.pairingWindowOpen)
    }
}
