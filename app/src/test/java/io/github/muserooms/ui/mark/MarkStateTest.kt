package io.github.muserooms.ui.mark

import io.github.muserooms.state.CallPhase
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.talking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkStateTest {
    private fun mark(st: io.github.muserooms.state.MuseRoomsUiState, commands: Boolean = false, shown: Boolean = true) =
        MarkState.of(st, commands, shown)

    @Test
    fun `it moves while Muse is at work, in a call or with this device's commands`() {
        assertEquals(MarkState.ONLINE, mark(homeState))
        assertEquals(MarkState.WORKING, mark(homeState, commands = true))
        for (phase in listOf(CallPhase.CONNECTING, CallPhase.WAKING_VM, CallPhase.THINKING)) {
            assertEquals(MarkState.WORKING, mark(talking(phase)))
        }
        assertEquals(MarkState.LISTENING, mark(talking(CallPhase.LISTENING)))
        assertEquals("nobody sees it move", MarkState.ONLINE, mark(homeState, commands = true, shown = false))
    }

    @Test
    fun `without a link it moves only while there is a network to try`() {
        val lost = homeState.copy(linkConnected = false)
        assertEquals(MarkState.CONNECTING, mark(lost))
        assertEquals(MarkState.OFFLINE, mark(lost.copy(networkUp = false)))
        assertEquals("a resting VM is not an outage", MarkState.SUSPENDED, mark(lost.copy(linkResting = true)))
        assertEquals(MarkState.SUSPENDED, mark(homeState.copy(suspendedVmId = "vm")))
    }

    @Test
    fun `the mic is off, and the red light with it`() {
        val muted = homeState.copy(hardwareMicMuted = true)
        assertEquals(MarkState.MUTED, mark(muted, commands = true))
        assertEquals(MarkState.MUTED_QUIET, mark(muted.copy(micMuteQuiet = true)))
        assertEquals("asleep comes first", MarkState.RESTING, mark(muted.copy(resting = true)))
        assertEquals("no link comes before all", MarkState.OFFLINE,
            mark(muted.copy(resting = true, linkConnected = false, networkUp = false)))
    }

    @Test
    fun `the light in the mark jumps up with a voice and sinks slowly`() {
        val level = MarkLevel()
        val up = level.follow(1_800)
        val down = up - level.follow(0)
        assertTrue("half way up at once: $up", up > 0.5f)
        assertTrue("not dark at once: $down", down < up / 2)
        repeat(40) { level.follow(50_000) }
        assertTrue("never past the top: ${level.value}", level.value in 0.99f..1f)
        level.reset()
        assertEquals(0f, level.value, 0f)
    }
}
