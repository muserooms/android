package io.github.muserooms.phone

import io.github.muserooms.phone.calls.CallRecord
import io.github.muserooms.phone.calls.HandsFreeState
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One call, told of by the iPhone's notifications and by the hands-free connection, stays one call. */
class CallSourcesTest {
    private val hanako = PhoneCaller("Hanako Yamada")
    private var now = 1_000_000L
    private val later = mutableListOf<Pair<Long, () -> Unit>>()
    private val state = MutableStateFlow(MuseRoomsUiState())
    private val history = mutableListOf<CallRecord>()
    private val told = mutableListOf<PhoneCalls>()
    private var recording = false
    private var shown = 0
    private val sources = CallSources(state, { now }, { now }, { ms, step -> later += now + ms to step }, { recording }, history::add, { shown++ }, told::add)

    private fun goesBy(ms: Long) {
        now += ms
        later.filter { it.first <= now }.also { later.removeAll(it) }.forEach { it.second() }
    }

    private val atRest = HandsFreeState(connected = true)
    private val talksHere = atRest.copy(active = true, soundHere = true)

    @Test fun aCallFromItsRingToTheHistory() {
        sources.line(atRest, muted = false)
        sources.noticed(PhoneCalls(hanako))
        sources.line(atRest.copy(ringing = true), muted = false)
        assertEquals(CallFace.Ringing(hanako, canAnswer = true), state.value.callFace)
        assertTrue("the question before the call goes", shown > 0)

        recording = true
        sources.noticed(PhoneCalls())
        sources.line(talksHere, muted = false)
        val talking = state.value.callFace as CallFace.Talking
        assertEquals("Hanako Yamada", talking.caller.name)
        assertTrue(state.value.callRecording)
        assertTrue(told.last().talking)
        assertNull(told.last().ringing)
        sources.line(talksHere, muted = true)
        assertTrue((state.value.callFace as CallFace.Talking).muted)

        goesBy(60_000)
        recording = false
        sources.line(atRest, muted = false)
        assertFalse(state.value.callRecording)
        assertEquals(PhoneCalls(), told.last())
        goesBy(5_000)
        assertNull(state.value.callFace)
        val call = history.single()
        assertEquals(CallRecord.Outcome.ANSWERED, call.outcome)
        assertTrue(call.here)
        assertEquals(60_000, call.talkMs)
    }

    /** Or the music would stay off, and Muse deaf, until the iPhone takes its notice away. */
    @Test fun theNoticeOfAnAnsweredCallDoesNotKeepThePhoneBusyAfterIt() {
        sources.line(atRest, muted = false)
        sources.noticed(PhoneCalls(hanako))
        sources.line(atRest.copy(ringing = true), muted = false)
        assertTrue(told.last().busy)
        sources.line(talksHere, muted = false)
        goesBy(60_000)
        assertNull("it rings no more", told.last().ringing)
        sources.line(atRest, muted = false)
        assertEquals(PhoneCalls(), told.last())
        goesBy(5_000)
        assertEquals(CallRecord.Outcome.ANSWERED, history.single().outcome)
        assertEquals(60_000, history.single().talkMs)
        // Somebody else, or the same one again once the notice was gone, does ring.
        val taro = PhoneCaller("Taro Suzuki")
        sources.noticed(PhoneCalls(taro))
        assertEquals(taro, told.last().ringing)
        sources.noticed(PhoneCalls())
        sources.noticed(PhoneCalls(hanako))
        assertEquals(hanako, told.last().ringing)
    }

    /** Nor does it come back as a ring when somebody else rang meanwhile and gave up. */
    @Test fun anAnsweredRingDoesNotComeBackAfterAnotherOne() {
        val taro = PhoneCaller("Taro Suzuki")
        sources.line(atRest, muted = false)
        sources.noticed(PhoneCalls(hanako))
        sources.line(atRest.copy(ringing = true), muted = false)
        sources.line(talksHere, muted = false)
        sources.noticed(PhoneCalls(taro))
        assertEquals(taro, told.last().ringing)
        sources.noticed(PhoneCalls(hanako))
        assertNull("Hanako was answered", told.last().ringing)
        goesBy(60_000)
        sources.line(atRest, muted = false)
        assertFalse(told.last().busy)
        goesBy(5_000)
        assertNull(state.value.callFace)
    }

    /** The same for the one who rang during the call and was taken then. */
    @Test fun aRingTakenDuringACallCountsNoMoreEither() {
        val taro = PhoneCaller("Taro Suzuki")
        sources.noticed(PhoneCalls(hanako))
        sources.line(talksHere.copy(number = "090-0000-0001"), muted = false)
        sources.noticed(PhoneCalls(taro))
        sources.line(talksHere.copy(number = "090-0000-0001", ringing = true), muted = false)
        assertEquals(taro, told.last().ringing)
        sources.line(talksHere.copy(number = "090-0000-0002"), muted = false)
        assertNull(told.last().ringing)
        sources.line(atRest, muted = false)
        assertFalse(told.last().busy)
    }

    /** An iPhone that shares no notifications still stops Muse and the music. */
    @Test fun aRingWithoutANotificationIsToldOfToo() {
        sources.line(atRest.copy(ringing = true), muted = false)
        assertTrue(told.last().busy)
    }

    @Test fun aNotificationThatStaysDoesNotKeepTheCallRinging() {
        sources.noticed(PhoneCalls(hanako))
        sources.line(atRest.copy(ringing = true), muted = false)
        sources.line(atRest, muted = false)
        assertEquals("the notification still says so", hanako, told.last().ringing)
        sources.noticed(PhoneCalls())
        assertEquals(PhoneCalls(), told.last())
        assertNull(state.value.callFace)
    }
}
