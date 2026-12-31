package io.github.muserooms.link

import io.github.muserooms.muse.protocol.EndCallResult
import org.junit.Assert.*
import org.junit.Test

class PendingEndCallsTest {
    private var now = 0L
    private var owner = "a"
    private val queue = PendingEndCalls({ owner }, { now })

    private fun add(id: String, vm: String = "vm"): PendingEndCalls.Item {
        assertTrue(queue.enqueue(owner, vm, id, id.encodeToByteArray()))
        return queue.snapshot(owner, vm).last()
    }

    @Test fun lateAcknowledgementCannotClearANewerPause() {
        val old = add("call")
        val current = add("call")
        assertFalse(queue.complete(old, EndCallResult.ACKNOWLEDGED))
        assertTrue(queue.paused)
        assertSame(current, queue.snapshot(owner, "vm").single())
        assertTrue(queue.complete(current, EndCallResult.ACKNOWLEDGED))
        assertFalse(queue.paused)
        assertFalse(queue.hasPending(owner))
    }

    @Test fun listeningGoesOnOnceTheEndIsGivenUp() {
        val item = add("call")
        repeat(2) {
            assertFalse(queue.complete(item, EndCallResult.UNCONFIRMED))
            assertTrue(queue.paused)
        }
        assertTrue(queue.complete(item, EndCallResult.UNCONFIRMED))
        assertFalse(queue.hasPending(owner))
        assertFalse(queue.paused)
        assertTrue(queue.complete(add("bad"), EndCallResult.REJECTED))
        assertFalse(queue.hasPending(owner))
        assertFalse(queue.paused)
    }

    @Test fun givingUpAnOlderEndLeavesTheNewerPause() {
        val old = add("old")
        add("new")
        assertFalse(queue.complete(old, EndCallResult.REJECTED))
        assertTrue(queue.paused)
    }

    @Test fun queueIsBoundedAndThePauseEndsWithIt() {
        repeat(5) { add(it.toString()) }
        assertEquals(listOf("1", "2", "3", "4"), queue.snapshot(owner, "vm").map { it.callId })
        now = 600_000L
        assertTrue(queue.paused)
        now = 600_001L
        assertFalse(queue.paused)
        assertTrue(queue.snapshot(owner, "vm").isEmpty())
    }

    @Test fun eachVmKeepsItsOwnEntryAndOwnerChangesDiscardBoth() {
        val previous = add("call")
        add("call", "other")
        assertSame(previous, queue.snapshot(owner, "vm").single())
        owner = "b"
        queue.retainOwner(owner)
        assertFalse(queue.enqueue("a", "vm", "stale", byteArrayOf()))
        assertFalse(queue.hasPending("a"))
        assertFalse(queue.paused)
    }
}
