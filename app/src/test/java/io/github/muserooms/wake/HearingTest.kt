package io.github.muserooms.wake

import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.voice.WakeEar
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What becomes of each frame of the microphone: heard for the wake word, given to a conversation, or neither. */
class HearingTest {
    private companion object {
        const val FRAME_MS = 40
        val ROOM = pcm(20)
        val SPEECH = pcm(4_000)
        val NOTHING = pcm(0)
        /** 40 ms at 24 kHz. */
        fun pcm(level: Int) = ByteArray(1_920) { if (it % 2 == 0) (level and 0xFF).toByte() else (level shr 8).toByte() }
    }

    private var now = 100_000L
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, hasSdkToken = true))
    private val preRoll = PreRollFrameBuffer()
    private val calls = WakeCallGuard()
    private val told = mutableListOf<String>()

    private val ear = object : WakeEar {
        var hears = false
        var fed = 0
        var resets = 0
        override fun reset() { resets++ }
        override fun feed(pcm24k: ShortArray, frames: Int): Boolean { fed++; return hears.also { hears = false } }
        override fun takePeakScore() = 0f
        override fun close() = Unit
    }
    private val switch = object : Hearing.Switch {
        override val present = true
        var muted: Boolean? = false
        override fun muted(now: Long) = muted
    }
    private val room = object : Hearing.Room {
        override val word = WakeWords.State()
        override var callActive = false
        override var block: String? = null
        var taken = false
        var cameBack = false
        /** Whether a conversation starts by the wake word. */
        var starts = true
        var heard = 0
        override fun micTaken() = taken
        override fun micCameBack() = cameBack
        override fun woke(generation: Long) { told += "woke $generation"; if (starts) { callActive = true; preRoll.startCapture(includePreRoll = false) } }
        override fun wokeAlone() { told += "alone" }
        override fun frameForCall() { told += "frame" }
        override fun overflow() { told += "overflow" }
        override fun heard(pcm: ByteArray?) { if (pcm == null) told += "off" else heard++ }
        override fun repairWord() { told += "repair" }
    }
    private fun hearing(deaf: Boolean = false) = Hearing(ear, WakeSensitivity.DEFAULT, deaf, state, preRoll, calls, room, switch) { now }
    private fun Hearing.frames(count: Int, pcm: ByteArray = ROOM) { repeat(count) { now += FRAME_MS; assertTrue(hear(pcm, calls.generation)) } }
    private fun forCall() = generateSequence { preRoll.pollTriggeredFrame() }.toList()

    @Test fun theRoomIsHeardForTheWakeWordAndIsNotForACall() {
        hearing().frames(3)
        assertTrue(state.value.wakeListeningActive)
        assertEquals("3 3", "${ear.fed} ${room.heard}")
        assertEquals(emptyList<String>(), told)
    }

    @Test fun onlyTheWakeWordMakesTheStartSound() {
        val h = hearing()
        h.frames(20); h.frames(5, SPEECH)
        ear.hears = true
        h.frames(1)
        assertEquals("woke 0", told.single())
        h.frames(17)
        assertEquals(1, told.count { it == "alone" })
        // Held back until that was clear, and then not for Muse: it was only the wake word.
        assertEquals(0, forCall().size)
        h.frames(2, SPEECH)
        assertEquals(2, forCall().size)
    }

    @Test fun whoGoesOnSpeakingLosesNoWord() {
        val h = hearing()
        h.frames(20); h.frames(5, SPEECH)
        ear.hears = true
        h.frames(1, SPEECH)
        h.frames(10, SPEECH)
        val given = forCall()
        assertTrue("the frames held back come too: ${given.size}", given.size > 10)
        assertFalse("alone" in told)
        h.frames(1, SPEECH)
        assertEquals("then one by one", 1, forCall().size)
    }

    @Test fun duringACallNothingWakes() {
        room.callActive = true
        preRoll.startCapture()
        val h = hearing()
        ear.hears = true
        h.frames(2, SPEECH)
        assertEquals(0, ear.fed)
        assertEquals("not for the recording of the owner's word either", 0, room.heard)
        assertEquals(listOf("frame", "frame"), told)
        assertFalse(state.value.wakeListeningActive)
    }

    @Test fun aCallTooFarBehindIsToldAndTheMicrophoneStaysOpen() {
        val small = PreRollFrameBuffer(maxPreRollBytes = 0, maxStartupBytes = 2_000)
        small.startCapture()
        room.callActive = true
        val h = Hearing(ear, WakeSensitivity.DEFAULT, false, state, small, calls, room, switch) { now }
        h.frames(2, SPEECH)
        assertEquals(listOf("frame", "overflow"), told)
    }

    /** The call closes, or has just: the word is heard along, but starts nothing. */
    @Test fun inAShortBlockTheDetectorHearsAlongButDoesNotWake() {
        room.block = "call_closing"
        val h = hearing()
        ear.hears = true
        h.frames(1)
        assertEquals(1, ear.fed)
        assertEquals("what it heard is forgotten", 1, ear.resets)
        assertEquals(emptyList<String>(), told)
        room.block = "end_unconfirmed"
        h.frames(1)
        assertEquals("a long one: not even that", 1, ear.fed)
        room.block = null
        ear.hears = true
        h.frames(1)
        assertEquals("woke 0", told.single())
    }

    @Test fun aWordWithoutACallLeavesNothingBehind() {
        room.starts = false
        val h = hearing()
        repeat(2) { ear.hears = true; h.frames(1) }
        assertEquals(listOf("woke 0", "woke 0"), told)
        assertTrue(state.value.wakeListeningActive)
    }

    @Test fun aNewGenerationForgetsWhatWasHeard() {
        val h = hearing()
        h.frames(1)
        calls.reset()
        h.frames(2)
        assertEquals(1, ear.resets)
    }

    @Test fun theSwitchCutsTheMicrophoneAtOnceAndIsShown() {
        val h = hearing()
        h.frames(1)
        switch.muted = true
        h.frames(1)
        assertTrue(state.value.hardwareMicMuted)
        assertFalse(state.value.micMuteQuiet || state.value.wakeListeningActive)
        assertEquals(listOf("off"), told)
        assertEquals(1, ear.fed)
    }

    /** A short press turns the light off, and the switch says on, but the microphone stays cut. */
    @Test fun onlyZerosAreAMutedMicrophoneWhateverTheSwitchSays() {
        val h = hearing()
        h.frames(14, NOTHING)
        assertFalse(state.value.hardwareMicMuted)
        h.frames(1, NOTHING)
        assertTrue(state.value.hardwareMicMuted && state.value.micMuteQuiet)
        h.frames(1)
        assertFalse(state.value.hardwareMicMuted || state.value.micMuteQuiet)
        assertTrue(state.value.wakeListeningActive)
    }

    @Test fun zerosWhileAnotherAppRecordsAreNoMutedMicrophone() {
        room.taken = true
        val h = hearing()
        h.frames(30, NOTHING)
        assertFalse(state.value.hardwareMicMuted || state.value.wakeListeningActive)
        room.cameBack = true
        assertFalse("it is opened anew", h.hear(NOTHING, calls.generation))
    }

    @Test fun aWordThatCannotBeReadIsTriedAgainNowAndThen() {
        val h = hearing(deaf = true)
        h.frames(100)
        assertEquals("within 4 s", emptyList<String>(), told)
        h.frames(50)
        assertEquals(1, told.count { it == "repair" })
        h.frames(1_500)
        assertEquals(2, told.count { it == "repair" })
        assertEquals("nothing to hear with", 0, ear.fed)
        assertFalse(state.value.wakeListeningActive)
    }
}
