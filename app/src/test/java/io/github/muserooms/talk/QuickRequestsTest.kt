package io.github.muserooms.talk

import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** A short request the device cannot read itself: Muse may run it, and then the conversation closes. */
class QuickRequestsTest {
    private var now = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING))
    private val calls = ActiveCall { now }
    private val closed = mutableListOf<Long>()
    private val quick = QuickRequests(scope, state, calls, { closed += it }, { null }, { _, _, _ -> }, { now })
    private val call = calls.begin("owner") { true }

    @After fun clean() = scope.cancel()

    private fun ask() = assertFalse(quick.take("ジャズを流して", 0L, call, "owner"))

    @Test fun museRunningItClosesTheCallOnce() {
        ask()
        assertTrue(state.value.quickPending)
        quick.museRan("chat.list")
        quick.museRan("media.play")
        quick.museRan("media.play")
        assertEquals(listOf(call), closed)
    }

    @Test fun afterMoreTalkOrTenSecondsTheCallStays() {
        ask()
        quick.moreSaid(call)
        quick.museRan("media.play")
        ask()
        now = 10_001L
        quick.museRan("media.play")
        assertTrue(closed.isEmpty())
    }

    @Test fun anOldCallsRequestDoesNotCloseTheNextCall() {
        ask()
        calls.finish(call)
        calls.begin("owner") { true }
        quick.museRan("media.play")
        assertTrue(closed.isEmpty())
    }

    @Test fun onlyTheCallThatHoldsTheCardBackLetsItGo() {
        ask()
        quick.showTalk(call + 1)
        assertTrue(state.value.quickPending)
        quick.showTalk(call)
        assertFalse(state.value.quickPending)
    }
}
