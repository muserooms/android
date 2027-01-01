package io.github.muserooms.wake

import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCalls
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.talk.ActiveCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WakeListenBlockTest {
    private val ready = MuseRoomsUiState(isPaired = true, hasSdkToken = true)

    private fun block(
        s: MuseRoomsUiState = ready,
        now: Long = 10_000L,
        call: Boolean = false,
        service: String? = null,
        muted: Boolean = false,
        taken: Boolean = false,
        deaf: Boolean = false,
    ) = Hearing.listenBlock(s, now, call, service, muted, taken, deaf)

    @Test
    fun aReadyStandbyListens() {
        assertEquals(ScreenStage.STANDBY, ready.effectiveStage)
        assertNull(block())
    }

    @Test
    fun eachReasonIsNamed() {
        assertEquals("call", block(call = true))
        assertEquals("end_unconfirmed", block(service = "end_unconfirmed"))
        assertEquals("wake_word_unreadable", block(deaf = true))
        assertEquals("after_hangup", block(ready.copy(postHangupGuardUntilElapsedMs = 20_000L)))
        assertNull("a conversation may wake Muse", block(ready.copy(linkConnected = false, vmUnreachable = true)))
        assertEquals("resting", block(ready.copy(resting = true)))
        assertEquals("mic_muted", block(muted = true))
        assertEquals("phone_call", block(ready.copy(phoneCalls = PhoneCalls(talking = true))))
        assertEquals("mic_in_use", block(taken = true))
    }

    @Test
    fun anIdleRestStillListens() {
        assertNull(block(ready.copy(resting = true, restListens = true)))
    }

    @Test
    fun aCallComesBeforeEverythingElse() {
        assertEquals("call", block(ready, call = true, muted = true))
    }
}

class WakeSensitivitySavedTest {
    @Test
    fun theSavedSensitivityComesBack() {
        assertEquals(io.github.muserooms.muse.wakeword.WakeSensitivity.HIGH, MuseRoomsRuntime.savedSensitivity("HIGH"))
        assertEquals(io.github.muserooms.muse.wakeword.WakeSensitivity.LOW, MuseRoomsRuntime.savedSensitivity("LOW"))
    }

    @Test
    fun nothingOrJunkIsTheDefault() {
        assertEquals(io.github.muserooms.muse.wakeword.WakeSensitivity.DEFAULT, MuseRoomsRuntime.savedSensitivity(null))
        assertEquals(io.github.muserooms.muse.wakeword.WakeSensitivity.DEFAULT, MuseRoomsRuntime.savedSensitivity("LOUD"))
    }
}

class ClosingHoldTest {
    private val running = kotlinx.coroutines.Job()

    @Test
    fun aClosingCallHoldsTheNextOneForAWhile() {
        org.junit.Assert.assertTrue(ActiveCall.closingHolds(running, 1_000L, 3_000L))
    }

    @Test
    fun aStuckCloseStopsHoldingAfterEightSeconds() {
        org.junit.Assert.assertFalse(ActiveCall.closingHolds(running, 1_000L, 9_000L))
    }

    @Test
    fun aFinishedOrMissingCloseHoldsNothing() {
        val done = kotlinx.coroutines.Job().also { it.complete() }
        org.junit.Assert.assertFalse(ActiveCall.closingHolds(done, 1_000L, 1_500L))
        org.junit.Assert.assertFalse(ActiveCall.closingHolds(null, 1_000L, 1_500L))
    }
}
