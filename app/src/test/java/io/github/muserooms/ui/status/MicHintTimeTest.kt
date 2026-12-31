package io.github.muserooms.ui.status

import io.github.muserooms.state.CallPhase
import io.github.muserooms.ui.homeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MicHintTimeTest {
    private val time = MicHintTime()
    private val muted = homeState.copy(hardwareMicMuted = true)

    @Test
    fun `a tap to talk shows it for a moment`() {
        assertFalse(time.shows(muted, 1_000))
        time.ask(1_000)
        assertTrue(time.shows(muted, 1_000))
        val again = 1_000 + time.lookAgainMs(muted, 1_000)!!
        assertFalse("gone at the next look", time.shows(muted, again))
        assertTrue("about three seconds", again in 4_000L..4_100L)
    }

    @Test
    fun `in a call it stays until the mic is on`() {
        val call = muted.copy(callPhase = CallPhase.LISTENING)
        assertTrue(time.shows(call, 1_000))
        assertTrue(time.shows(call, 600_000))
        assertNull(time.lookAgainMs(call, 1_000))
        assertFalse(time.shows(call.copy(hardwareMicMuted = false), 600_000))
    }

    @Test
    fun `turning the mic on ends it for good`() {
        time.ask(1_000)
        assertFalse(time.shows(homeState, 1_500))
        assertEquals("off again a moment later: nobody asked to talk", false, time.shows(muted, 2_000))
    }
}
