package io.github.muserooms.ui.room

import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.Problem
import io.github.muserooms.ui.common.PerimeterFrameView.SignalMode
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.status.EdgeLight
import io.github.muserooms.ui.talking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SceneLoopTest {
    private val loop = SceneLoop()
    private fun follow(
        st: MuseRoomsUiState = homeState, open: Boolean = false, asleep: Boolean = false, ring: Boolean = false, music: Boolean = false,
        made: Set<String> = setOf("incoming", "music"),
    ) = loop.follow(st, open, asleep, ring, music) { it in made }

    @Test
    fun `a loop that plays is not started again`() {
        assertEquals("idle", follow())
        assertNull(follow())
        loop.forget()
        assertEquals("a new scene starts its own", "idle", follow())
    }

    @Test
    fun `the room keeps still until Muse first thinks, and then follows the conversation`() {
        follow()
        assertNull(follow(talking(CallPhase.CONNECTING), open = true))
        assertNull(follow(talking(CallPhase.LISTENING), open = true))
        assertEquals("think", follow(talking(CallPhase.THINKING), open = true))
        assertEquals("speak", follow(talking(CallPhase.SPEAKING), open = true))
        assertEquals("listen", follow(talking(CallPhase.LISTENING), open = true))
        assertEquals("idle", follow())
        assertNull("the next one begins still again", follow(talking(CallPhase.LISTENING), open = true))
    }

    @Test
    fun `Muse talks in its room outside a conversation, even from sleep`() {
        assertEquals("sleep", follow(asleep = true))
        assertEquals("speak", follow(homeState.copy(museSpeaking = true), asleep = true))
        assertEquals("sleep", follow(asleep = true))
        assertEquals("speak", follow(talking(CallPhase.SPEAKING).copy(museCalling = true)))
    }

    @Test
    fun `a ringing iPhone comes before the music, if Muse made loops for them`() {
        val ringing = homeState.copy(callFace = CallFace.Ringing(PhoneCaller("Hanako"), canAnswer = true))
        assertEquals("music", follow(music = true))
        assertEquals("incoming", follow(ringing, ring = true, music = true))
        assertEquals("idle", follow(ringing, ring = true, music = true, made = emptySet()))
    }
}

class EdgeLightTest {
    private val looks = mutableListOf<Long>()
    private val edge = EdgeLight { looks += it }
    private val broken = homeState.copy(problem = Problem(Problem.Kind.OTHER, "No link"))

    @Test
    fun `an error glows red for a moment, once`() {
        assertEquals(SignalMode.ERROR, edge.follow(broken, 1_000))
        val again = 1_000 + looks.single()
        assertEquals(SignalMode.OFF, edge.follow(broken, again))
        assertEquals("another one glows anew", SignalMode.ERROR, edge.follow(broken.copy(problem = Problem(Problem.Kind.OTHER, "Other")), again))
        assertEquals(SignalMode.OFF, edge.follow(homeState, again + 1))
    }

    @Test
    fun `an error in a conversation waits for its end`() {
        assertEquals(SignalMode.LISTENING, edge.follow(broken.copy(callPhase = CallPhase.LISTENING), 1_000))
        assertEquals(SignalMode.ERROR, edge.follow(broken, 60_000))
    }

    @Test
    fun `an unclear answer is yellow until Muse listens again`() {
        val unclear = talking(CallPhase.SPEAKING).copy(museCalling = true, museUnclear = true)
        assertEquals(SignalMode.UNCLEAR, edge.follow(unclear, 0))
        assertEquals(SignalMode.LISTENING, edge.follow(unclear.copy(callPhase = CallPhase.LISTENING), 0))
        assertEquals(SignalMode.SPEAKING, edge.follow(talking(CallPhase.SPEAKING), 0))
    }

    @Test fun aConversationThatFailedIsYellowForAsLongAsItsCard() {
        val failed = broken.copy(callFailure = CallFailure(CallFailure.Why.UNREACHABLE))
        assertEquals(SignalMode.FAILED, edge.follow(failed, 1_000L))
        assertEquals(SignalMode.FAILED, edge.follow(failed, 25_000L))
        // Its error was told with it: no red flash after the card.
        assertEquals(SignalMode.OFF, edge.follow(broken, 26_000L))
        assertEquals(SignalMode.CONNECTING, edge.follow(failed.copy(callPhase = CallPhase.CONNECTING), 27_000L))
    }
}
