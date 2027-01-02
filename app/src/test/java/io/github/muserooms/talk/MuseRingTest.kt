package io.github.muserooms.talk

import io.github.muserooms.base.EndReason
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class MuseRingTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val state = MutableStateFlow(MuseRoomsUiState())
    private val calls = ActiveCall { 0L }
    private val hangUps = mutableListOf<String>()
    private val starts = mutableListOf<String>()
    /** What the owner says or presses a moment after the microphone opened. */
    private var onListening = {}
    /** On the test's own thread, so an answer is taken in whole before the ring looks again. */
    private lateinit var owner: CoroutineScope
    private var now = 0L
    private val room = object : MuseRing.Room {
        var onPhone = false
        /** The conversation after the answer button does not open. */
        var closed = false
        /** For how many more tries the call before is not closed yet. */
        var closing = 0
        var recording = false
        override fun recordingVoice() = recording
        override fun ownerOnPhone() = onPhone || state.value.phoneCalls.busy
        var away = false
        override fun phoneAway() = away
        override fun startTalk(opening: Opening): Boolean {
            val greeting = opening == Opening.MuseFirst
            if (closing > 0) { closing--; return false }
            starts += if (greeting) "greeting" else "answering"
            if (greeting && closed) { now += 1_000L; return false }
            calls.begin("owner") { true }
            owner.launch { delay(20L); onListening() }
            return true
        }
        override fun hangUp(reason: EndReason, expectedCall: Long?, chime: Boolean) {
            if (calls.stop(expectedCall, reason) { false } != null) hangUps += reason.code
        }
        /** For how many more looks Muse's message sounds. */
        var sounding = 0
        override fun voicePlaying() = sounding > 0 && sounding-- > 0
        var silenced = 0
        override fun stopVoice() { silenced++ }
    }
    private val ring = MuseRing(scope, state, calls, room) { now }

    @After fun clean() = scope.cancel()

    private fun ringAndAnswer(speak: suspend (() -> Boolean) -> Unit = {}) = rung(speak).getString("answer")

    /** A ring that never ends fails here, and does not hold up the other tests. */
    private fun rung(speak: suspend (() -> Boolean) -> Unit = {}) = runBlocking { owner = this; withTimeout(30_000) { ring.call("topic", speak) } }

    @Test fun aYesGoesOnInTheSameCall() {
        onListening = { ring.answered(true, calls.gen) }
        assertEquals("accepted", ringAndAnswer())
        assertTrue(calls.active)
        assertTrue(state.value.museCallTalk)
        assertTrue(hangUps.isEmpty())
        assertFalse(state.value.museCalling)
    }

    @Test fun aNoEndsIt() {
        onListening = { ring.answered(false, calls.gen) }
        assertEquals("declined", ringAndAnswer())
        assertEquals(listOf("muse_call_declined"), hangUps)
    }

    @Test fun anUnclearAnswerIsAskedForTwiceMore() {
        onListening = { ring.answered(null, calls.gen) }
        assertEquals("unclear", ringAndAnswer())
        assertEquals(3, starts.size)
        assertEquals(List(3) { "muse_call_unclear" }, hangUps)
    }

    /** The call that heard them is closing: an answer taken from it would open a conversation that is over. */
    @Test fun wordsAfterAnUnclearAnswerInTheSameCallAreNoAnswer() {
        onListening = {
            val heard = calls.gen
            if (starts.size == 1) { ring.answered(null, heard); ring.answered(true, heard) } else ring.answered(false, heard)
        }
        assertEquals("declined", ringAndAnswer())
        assertEquals(2, starts.size)
        assertEquals(listOf("muse_call_unclear", "muse_call_declined"), hangUps)
    }

    @Test fun theButtonClosesTheListeningCallAndMuseSpeaksFirst() {
        onListening = { if (starts.last() == "answering") ring.accept() }
        assertEquals("accepted", ringAndAnswer())
        assertEquals(listOf("answering", "greeting"), starts)
        assertEquals(listOf("muse_call_answered"), hangUps)
        assertFalse(state.value.museConnecting)
    }

    @Test fun aConversationThatCannotOpenIsNotToldAsAccepted() {
        room.closed = true
        onListening = { ring.accept() }
        val told = rung {}
        assertEquals("no_answer", told.getString("answer"))
        assertTrue(told.getString("note"), "could not open" in told.getString("note"))
        assertTrue(starts.count { it == "greeting" } > 1)
        assertFalse(state.value.museConnecting)
    }

    @Test fun thePhoneRingingDuringTheMessageEndsIt() {
        assertEquals("no_answer", ringAndAnswer { onlyIf -> assertTrue(onlyIf()); room.onPhone = true; assertFalse(onlyIf()) })
        assertTrue(starts.isEmpty())
    }

    @Test fun theMicrophoneWaitsForTheEndOfTheMessage() {
        room.sounding = 2
        onListening = { assertEquals(0, room.sounding); ring.answered(true, calls.gen) }
        assertEquals("accepted", ringAndAnswer())
    }

    /** Muse would take them for not there, and write to them while they talk to her. */
    @Test fun theOwnersOwnConversationIsNotToldAsNoAnswer() {
        val told = rung { ring.takenByOwner() }
        assertEquals("accepted", told.getString("answer"))
        assertTrue(told.getString("note"), "on their own" in told.getString("note"))
        assertTrue("no second microphone", starts.isEmpty())
        assertFalse(state.value.museCalling)
        // Nothing rings: nothing to end.
        ring.takenByOwner()
        assertEquals("accepted", ringAndAnswer { onListening = { ring.answered(true, calls.gen) } })
    }

    /** Dialling, too: her call would ring into it. */
    @Test fun itDoesNotRingWhileTheOwnerIsOnThePhone() {
        room.onPhone = true
        assertEquals("busy", (runCatching { ringAndAnswer { fail("spoke") } }.exceptionOrNull() as? CommandFailure)?.code)
        assertFalse(state.value.museCalling)
    }

    /** The time runs from when the microphone listens, and silence hangs up. */
    @Test fun silenceEndsIt() {
        onListening = {
            now += 60 * 60_000L
            state.value = state.value.copy(callPhase = CallPhase.LISTENING)
            owner.launch { delay(400L); now += 60 * 60_000L }
        }
        assertEquals("no_answer", ringAndAnswer())
        assertEquals(listOf("no_answer"), hangUps)
        assertEquals(1, starts.size)
    }

    @Test fun afterAnUnclearAnswerItWaitsForTheCallToClose() {
        onListening = { if (starts.size == 1) { room.closing = 2; ring.answered(null, calls.gen) } else ring.answered(true, calls.gen) }
        assertEquals("accepted", ringAndAnswer())
        assertEquals(0, room.closing)
        assertEquals(2, starts.size)
    }

    @Test fun withoutAMicrophoneTheFirstTimeItIsOver() {
        room.closing = 2
        assertEquals("no_answer", ringAndAnswer())
        assertEquals(1, room.closing)
    }

    @Test fun hangingUpWhileItWaitsIsNoAnswer() = runBlocking {
        owner = this
        val answer = async { ring.call("topic") {}.getString("answer") }
        // It has opened the microphone and waits.
        while (!calls.active) yield()
        calls.stop(null, EndReason.USER_HANGUP) { true }
        assertEquals("no_answer", answer.await())
        assertTrue(hangUps.isEmpty())
    }

    @Test fun itDoesNotRingIntoAConversation() {
        calls.begin("owner") { true }
        try {
            ringAndAnswer()
            fail("rang")
        } catch (e: CommandFailure) {
            assertFalse(state.value.museCalling)
        }
    }

    @Test fun itNeverRingsWhileTheOwnerIsBusyOrDoesNotWantToBeHeard() {
        val idle = state.value
        val busy = listOf(
            idle.copy(phoneCalls = PhoneCalls(ringing = PhoneCaller("Hanako"))), idle.copy(phoneCalls = PhoneCalls(talking = true)),
            idle.copy(museCalling = true), idle.copy(museConnecting = true), idle.copy(resting = true, restListens = false),
        )
        fun refused() = assertEquals("busy", (runCatching { ringAndAnswer { fail("spoke") } }.exceptionOrNull() as? CommandFailure)?.code)
        for (s in busy) { state.value = s; refused(); assertEquals(s, state.value) }
        state.value = idle
        room.recording = true
        refused()
        room.recording = false
        room.away = true
        refused()
        assertTrue(starts.isEmpty())
    }

    @Test fun aRestThatStillListensCanBeRungInto() {
        state.value = state.value.copy(resting = true, restListens = true)
        onListening = { ring.answered(true, calls.gen) }
        assertEquals("accepted", ringAndAnswer())
    }

    @Test fun decliningDuringTheMessageStopsItAndOpensNoMicrophone() {
        assertEquals("declined", ringAndAnswer { onlyIf -> ring.decline(); assertFalse(onlyIf()) })
        assertTrue(starts.isEmpty())
        assertEquals(1, room.silenced)
        // The card is gone: a second press changes nothing.
        ring.accept()
        ring.decline()
        assertTrue(starts.isEmpty())
        assertFalse(state.value.museConnecting)
    }

    @Test fun aRingThatIsCancelledLeavesNoMicrophoneOpen() = runBlocking {
        owner = this
        val answer = async { ring.call("topic") {} }
        while (!calls.active) yield()
        answer.cancelAndJoin()
        assertEquals(listOf("muse_call_cancelled"), hangUps)
        assertFalse(calls.active)
        assertFalse(state.value.museCalling)
        assertEquals(1, room.silenced)
    }
}
