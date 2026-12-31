package io.github.muserooms.room

import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The screen at rest, and what ends it. */
class ScreenRestTest {
    private val state = MutableStateFlow(MuseRoomsUiState())
    private val wakeCalls = WakeCallGuard()
    private val rest = ScreenRest(state, wakeCalls)

    @Test fun aRestCanListenOnOrNot() {
        rest.set(true, listens = true)
        assertTrue(state.value.resting && state.value.restListens)
        rest.set(true)
        assertTrue(state.value.resting)
        assertFalse(state.value.restListens)
        rest.set(false, listens = true)
        assertFalse(state.value.resting || state.value.restListens)
    }

    /** A wake word heard just before the change must not start a call after it. */
    @Test fun onlyAChangeDropsAWakeWordHeardBefore() {
        val heard = wakeCalls.generation
        rest.set(false)
        rest.end()
        assertTrue(wakeCalls.accepts(heard))
        rest.set(true)
        assertFalse(wakeCalls.accepts(heard))
        val later = wakeCalls.generation
        rest.set(true)
        assertEquals(later, wakeCalls.generation)
    }

    @Test fun aCallEndsTheRest() {
        rest.set(true)
        rest.follow(state.value)
        assertTrue(state.value.resting)
        rest.follow(state.value.copy(callPhase = CallPhase.CONNECTING))
        assertFalse(state.value.resting)
    }

    @Test fun whatNeedsTheScreenEndsTheRest() {
        rest.set(true)
        rest.end()
        assertFalse(state.value.resting)
    }
}
