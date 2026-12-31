package io.github.muserooms.ui.call

import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallOpeningTest {
    private val opening = CallOpening()
    private val listening = MuseRoomsUiState(callPhase = CallPhase.LISTENING)
    private val thinking = MuseRoomsUiState(callPhase = CallPhase.THINKING)

    private fun follow(st: MuseRoomsUiState, now: Long = 1_000L, asking: Boolean = false) = opening.follow(st, asking, now)

    @Test
    fun `listening alone leaves the home screen`() {
        assertFalse(follow(listening))
        assertFalse(opening.open)
    }

    @Test
    fun `the first answer opens it after a short wait`() {
        assertTrue("asks for another look", follow(thinking, now = 1_000L))
        assertFalse(opening.open)
        assertFalse("only once", follow(thinking, now = 1_000L + CallOpening.WAIT_MS - 1))
        assertFalse(opening.open)
        follow(thinking, now = 1_000L + CallOpening.WAIT_MS)
        assertTrue(opening.open)
    }

    @Test
    fun `speaking and captions count as an answer too`() {
        assertTrue(follow(MuseRoomsUiState(callPhase = CallPhase.SPEAKING)))
        assertTrue(CallOpening().follow(listening.copy(transcriptText = "Hello"), false, 1_000L))
    }

    @Test
    fun `it stays open while Muse listens again`() {
        opening.open = true
        follow(listening)
        assertTrue(opening.open)
    }

    @Test
    fun `a video call and the answer to Muse's call open it at once`() {
        follow(listening.copy(videoCallEnabled = true))
        assertTrue(opening.open)
        val answer = CallOpening()
        answer.follow(listening.copy(museCallTalk = true), false, 1_000L)
        assertTrue(answer.open)
    }

    @Test
    fun `the end of the call closes it, and the next one waits anew`() {
        follow(thinking, now = 1_000L)
        follow(MuseRoomsUiState(), now = 1_100L)
        assertTrue(follow(thinking, now = 5_000L))
        assertFalse(opening.open)
    }

    @Test
    fun `the call card takes its place`() {
        val answered = thinking.copy(museCallTalk = true)
        for (st in listOf(answered.copy(museCalling = true), answered.copy(phoneHeld = true))) {
            opening.open = true
            follow(st)
            assertFalse(opening.open)
        }
        opening.open = true
        follow(answered, asking = true)
        assertFalse(opening.open)
    }

    @Test
    fun `a possible quick action starts the wait again`() {
        follow(thinking, now = 1_000L)
        follow(thinking.copy(quickPending = true), now = 1_500L)
        assertTrue(follow(thinking, now = 2_000L))
        assertFalse(opening.open)
    }
}
