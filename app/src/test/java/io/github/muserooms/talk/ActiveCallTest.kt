package io.github.muserooms.talk

import io.github.muserooms.base.EndReason
import kotlinx.coroutines.Job
import org.junit.Assert.*
import org.junit.Test

class ActiveCallTest {
    private var now = 0L
    private val calls = ActiveCall { now }

    private fun begin(owner: String = "owner") = calls.begin(owner) { true }

    @Test fun oneConversationAtATimeAndEachHasItsOwnNumber() {
        val first = begin()
        assertTrue(calls.isOn(first))
        assertEquals("owner", calls.ownerKey)
        assertEquals(0L, begin("other"))
        assertTrue(calls.finish(first))
        val second = begin()
        assertNotEquals(first, second)
        assertFalse(calls.isOn(first))
        assertFalse(calls.isOn(0L))
    }

    @Test fun aRefusedStartLeavesNothingOn() {
        assertEquals(0L, calls.begin("owner") { false })
        assertFalse(calls.active)
        assertEquals("", calls.ownerKey)
    }

    @Test fun whatComesLateFromAnOldCallChangesNothing() {
        val old = begin()
        calls.finish(old)
        val next = begin()
        val job = Job()
        calls.attach(next, job)

        assertNull(calls.stop(old, EndReason.USER_HANGUP) { true })
        assertFalse(calls.finish(old))
        var kept = false
        var dropped = false
        assertFalse(calls.choose(old, on = { kept = true }, off = { dropped = true }))
        assertFalse(kept)
        assertTrue(dropped)
        val late = Job()
        calls.attach(old, late)
        assertTrue(late.isCancelled)

        assertTrue(calls.isOn(next))
        assertSame(job, calls.stop(next, EndReason.USER_HANGUP) { true }!!.job)
    }

    /** The chat changes: the last conversation still closes while the screen waits for the next one. */
    @Test fun aHangUpWhileTheNextChatIsAwaitedStillWaitsForTheLastOne() {
        val call = begin()
        val job = Job()
        calls.attach(call, job)
        calls.stop(call, EndReason.USER_HANGUP) { true }
        now += 1_500
        assertTrue(calls.stop(null, EndReason.USER_HANGUP) { true }!!.wasActive)
        assertTrue(calls.closingHolds())
        job.complete()
        assertFalse(calls.closingHolds())
    }

    @Test fun aHangUpAndTheEndByItselfCountOnce() {
        val call = begin()
        assertTrue(calls.stop(null, EndReason.USER_HANGUP) { true }!!.wasActive)
        assertFalse(calls.finish(call))
        assertFalse(calls.stop(null, EndReason.USER_HANGUP) { false }!!.wasActive)
        // The screen may still show a conversation nobody runs: a preview.
        assertTrue(calls.stop(null, EndReason.USER_HANGUP) { true }!!.wasActive)
    }

    /** Or it would be logged as ended for the reason of the one before. */
    @Test fun theReasonOfAHangUpIsThatCallsOnly() {
        val first = begin()
        calls.stop(first, EndReason.END_WORD) { true }
        val second = begin()
        assertEquals(EndReason.END_WORD, calls.whyStopped(first))
        assertNull(calls.whyStopped(second))
    }

    @Test fun aCallStillClosingHoldsTheNextOneForEightSeconds() {
        val job = Job()
        now = 1_000L
        calls.attach(begin(), job)
        calls.stop(null, EndReason.USER_HANGUP) { true }
        assertTrue(calls.closingHolds())
        assertEquals(0L, begin())
        now = 9_000L
        assertFalse(calls.closingHolds())
        assertNotEquals(0L, begin())
    }

    @Test fun aClosedCallHoldsNothing() {
        val job = Job()
        calls.attach(begin(), job)
        calls.stop(null, EndReason.USER_HANGUP) { true }
        job.complete()
        assertNotEquals(0L, begin())
    }
}
