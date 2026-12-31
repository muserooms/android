package io.github.muserooms.phone.nearby

import io.github.muserooms.FakePrefs
import io.github.muserooms.service.Pauses
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whose phone counts, and what is kept of the owner's choice. */
class ChosenPhoneTest {
    private val hers = BondedPhone("AA:BB:CC:DD:EE:01", "Hanako's iPhone")
    private val his = BondedPhone("AA:BB:CC:DD:EE:02", "Taro's iPhone")

    private class Radio : ChosenPhone.Radio {
        val near = mutableSetOf<String>()
        val asked = mutableListOf<String>()
        var broken = false
        override val mayConnect = true
        override fun isConnected(address: String) = address in near
        override fun connect(address: String): Boolean {
            asked += address
            if (broken) error("Bluetooth is off")
            return true
        }
    }

    private class Room : ChosenPhone.Room {
        /** Whose calls and notifications are read, and whether they can be. */
        var followed: Pair<String?, Boolean>? = null
        var changes = 0
        var talksEnded = 0
        override fun chosenChanged() { changes++ }
        override fun follow(address: String?, connected: Boolean) { followed = address to connected }
        override fun wentAway() { talksEnded++ }
    }

    private val radio = Radio()
    private val room = Room()
    private val prefs = FakePrefs()
    private val pauses = Pauses()
    private var state = MutableStateFlow(MuseRoomsUiState())
    private var phone = appStarts()

    private fun appStarts(): ChosenPhone {
        state = MutableStateFlow(MuseRoomsUiState())
        return ChosenPhone(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), state, { prefs }, radio, room, pauses::wait).also { it.restore() }
    }

    @Test fun ofTwoConnectedPhonesOnlyTheChosenOneIsFollowed() {
        radio.near += listOf(hers.address, his.address)
        phone.choose(his)
        assertEquals(his.address to true, room.followed)
        assertEquals(his.name, state.value.phoneName)
        phone.onConnection(hers.address, true)
        assertEquals(his.address to true, room.followed)
        // Hers leaves: his is still here, and so is the conversation.
        phone.setRequired(true)
        phone.onConnection(hers.address, false)
        assertTrue(state.value.phoneConnected)
        assertEquals(0, room.talksEnded)
        phone.choose(hers.copy(address = hers.address.lowercase()))
        assertEquals(hers.address, room.followed?.first)
        assertEquals(3, room.changes)
    }

    @Test fun anotherPhoneDoesNotStandInForTheChosenOne() {
        phone.choose(his)
        phone.setRequired(true)
        phone.onConnection(hers.address, true)
        assertFalse(state.value.phoneConnected)
        assertTrue(phone.blocksTalk)
        assertEquals(his.address to false, room.followed)
    }

    @Test fun theChoiceSurvivesARestart() {
        phone.choose(his)
        phone.setRequired(true)
        phone.setAutoConnect(true)
        phone = appStarts()
        assertEquals(his.address, phone.address)
        assertEquals(his.name, state.value.phoneName)
        assertTrue(state.value.phoneRequired)
        assertTrue(state.value.phoneAutoConnect)
        assertTrue(phone.blocksTalk)
        // The switches off are kept too.
        phone.setRequired(false)
        phone.setAutoConnect(false)
        phone = appStarts()
        assertFalse(state.value.phoneRequired)
        assertFalse(state.value.phoneAutoConnect)
        assertFalse(phone.blocksTalk)
    }

    @Test fun aClearedPhoneStaysClearedAfterARestart() {
        phone.choose(his)
        phone.choose(null)
        phone = appStarts()
        assertNull(phone.address)
        assertEquals("", state.value.phoneName)
        assertNull(prefs.getString("phone_name", null))
    }

    @Test fun aPhoneSetBeforeTheSwitchExistedIsStillRequired() {
        assertFalse(state.value.phoneRequired)
        prefs.edit().putString("phone_address", his.address)
        phone = appStarts()
        assertTrue(state.value.phoneRequired)
        assertEquals(his.address, state.value.phoneName)
    }

    @Test fun theConversationEndsOnlyWhenTalkNeedsThePhoneThatLeaves() {
        radio.near += his.address
        phone.choose(his)
        phone.setRequired(false)
        phone.onConnection(his.address, false)
        assertEquals(0, room.talksEnded)
        phone.setRequired(true)
        phone.onConnection(his.address, true)
        phone.onConnection(his.address, false)
        // Each of its connections tells that it is gone.
        phone.onConnection(his.address, false)
        assertEquals(1, room.talksEnded)
        phone.onConnection(his.address, true)
        phone.onConnection(null, false)
        assertEquals(2, room.talksEnded)
        assertEquals(his.address to false, room.followed)
    }

    @Test fun itReachesOutOnlyWhileTheChosenPhoneIsAway() {
        phone.choose(his)
        phone.ensureReachLoop()
        phone.ensureReachLoop()
        assertEquals("one loop, soon after the start", listOf(5_000L), pauses.now)
        pauses.pass()
        assertEquals("the owner did not turn it on", emptyList<String>(), radio.asked)
        phone.setAutoConnect(true)
        assertEquals(listOf(30_000L), pauses.now)
        pauses.pass()
        assertEquals(listOf(his.address), radio.asked)
        phone.onConnection(his.address, true)
        pauses.pass()
        assertEquals(1, radio.asked.size)
        phone.onConnection(his.address, false)
        pauses.pass()
        assertEquals(2, radio.asked.size)
    }

    @Test fun aFailedAttemptIsNotTheLast() {
        phone.choose(his)
        phone.setAutoConnect(true)
        phone.ensureReachLoop()
        radio.broken = true
        repeat(2) { pauses.pass() }
        assertEquals(2, radio.asked.size)
    }
}
