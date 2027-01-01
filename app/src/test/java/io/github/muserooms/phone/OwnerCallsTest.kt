package io.github.muserooms.phone

import io.github.muserooms.base.EndReason
import io.github.muserooms.service.Pauses
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The owner's phone calls come before Muse and the music, except where the owner asks for Muse in the middle of one. */
class OwnerCallsTest {
    private val steps = mutableListOf<String>()

    private inner class Line : OwnerCalls.Line {
        override var connected = true
        override var talking = false
        override var held = false
            set(on) { field = on; steps += if (on) "hold" else "go on" }
        override fun dial(digits: String) { steps += "dial $digits" }
        override fun hangUp() { steps += "end phone call" }
    }

    private inner class Room : OwnerCalls.Room {
        override var inTalk = false
        var canTalk = true
        var recordingStopped = 0
        override fun stopRecordingVoice() { recordingStopped++ }
        override fun startTalk(): Boolean { steps += "talk"; inTalk = canTalk; return canTalk }
        override fun hangUp(reason: EndReason, expectedCall: Long?) { steps += "end talk: ${reason.code}" + (expectedCall?.let { " $it" } ?: ""); inTalk = false }
        override fun stopVoice() { steps += "voice off" }
        override fun ringing(on: Boolean) = Unit
        override fun quiet(busy: Boolean) { steps += if (busy) "music off" else "music back" }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val state = MutableStateFlow(MuseRoomsUiState())
    private var line: Line? = Line()
    private val room = Room()
    private val pauses = Pauses()
    private val calls = OwnerCalls(scope, state, { line }, room, pauses::wait)

    private val rings = PhoneCalls(PhoneCaller("Hanako Yamada"))

    @After fun stop() = scope.cancel()

    /** The owner talks on the phone here and says "Hey Muse". */
    private fun asideInACall() {
        line!!.talking = true
        calls.follow(PhoneCalls(talking = true))
        steps.clear()
        calls.talkInCall()
    }

    @Test fun aRingingPhoneEndsTheConversationAndTheMusic() {
        room.inTalk = true
        calls.follow(rings)
        assertEquals(listOf("music off", "end talk: phone_ringing", "voice off"), steps)
        assertEquals("nobody goes on saying the wake word", 1, room.recordingStopped)
        assertTrue(calls.ownerOnPhone)
        steps.clear()
        // The same call told of again changes nothing.
        calls.follow(rings.copy())
        assertEquals(emptyList<String>(), steps)
        calls.follow(PhoneCalls())
        assertEquals(listOf("music back"), steps)
        assertFalse(calls.ownerOnPhone)
    }

    @Test fun aCallThatOnlyItsSoundTellsOfCountsToo() {
        assertFalse(calls.ownerOnPhone)
        line!!.talking = true
        assertTrue(calls.ownerOnPhone)
    }

    @Test fun theCallIsHeldWhileTheOwnerTalksToMuse() {
        asideInACall()
        assertEquals(listOf("hold", "talk"), steps)
        assertTrue(state.value.phoneHeld)
        // The held call changes: the conversation it is held for goes on.
        calls.follow(PhoneCalls(talking = true, dialing = true))
        assertTrue(room.inTalk)
        // Another one rings: that needs the owner.
        calls.follow(rings.copy(talking = true))
        assertFalse(room.inTalk)
        assertTrue("end talk: phone_ringing" in steps)
    }

    /** The screen of a held call has neither the conversation's window nor its button, so it must not outlive the call. */
    @Test fun theConversationGoesOnAsAnyOtherWhenTheOtherSideHangsUp() {
        asideInACall()
        line!!.talking = false
        calls.follow(PhoneCalls())
        val end = System.nanoTime() + 5_000_000_000L
        while (state.value.phoneHeld) { assertTrue("still held", System.nanoTime() < end); Thread.sleep(5) }
        assertTrue("Muse is not cut off", room.inTalk)
        // The next call ends it, as any conversation.
        calls.follow(rings)
        assertFalse(room.inTalk)
    }

    @Test fun theCallGoesOnAtOnceWhenMuseCannotTalk() {
        room.canTalk = false
        asideInACall()
        assertEquals(listOf("hold", "talk", "go on"), steps)
        assertFalse(state.value.phoneHeld)
    }

    @Test fun thereIsNoAsideWithoutACallHere() {
        calls.follow(PhoneCalls(talking = true))
        steps.clear()
        // The owner talks on the iPhone itself.
        calls.talkInCall()
        assertEquals(emptyList<String>(), steps)
    }

    @Test fun theOwnersWordsEndTheHeldCall() {
        asideInACall()
        steps.clear()
        assertFalse(calls.endsCall("明日の予定は？", 7))
        assertEquals(emptyList<String>(), steps)
        assertTrue(calls.endsCall("電話切って", 7))
        assertEquals(listOf("end phone call", "end talk: phone_hang_up 7"), steps)
    }

    @Test fun theSameWordsOutsideAPhoneCallEndNothing() {
        room.inTalk = true
        assertFalse(calls.endsCall("電話切って", 7))
        assertEquals(emptyList<String>(), steps)
    }

    @Test fun museHasHerAnswerBeforeTheCallIsPlaced() {
        room.inTalk = true
        calls.place("0900000000")
        assertEquals(emptyList<String>(), steps)
        pauses.pass()
        assertEquals(listOf("end talk: phone_calling", "dial 0900000000"), steps)
    }

    @Test fun nobodyIsCalledWhenThePhoneRangMeanwhile() {
        calls.place("0900000000")
        calls.follow(rings)
        steps.clear()
        pauses.pass()
        assertEquals(emptyList<String>(), steps)
    }

    @Test fun museIsToldWhyNoCallCanBeMade() {
        assertNull(calls.outProblem())
        calls.follow(rings)
        assertEquals("The owner is on the phone already.", calls.outProblem())
        line!!.connected = false
        assertTrue(calls.outProblem()!!.startsWith("The iPhone is not connected"))
        line = null
        assertTrue(calls.outProblem()!!.contains("not set up for phone calls"))
    }
}
