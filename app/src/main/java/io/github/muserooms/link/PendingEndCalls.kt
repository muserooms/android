package io.github.muserooms.link

import android.os.SystemClock
import io.github.muserooms.muse.protocol.EndCallResult

/** Retry only on the original pairing and VM. Nothing here holds a live connection. */
internal class PendingEndCalls(
    private val currentOwner: () -> String?,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) {
    class Item(
        val ownerKey: String,
        val vmId: String,
        val callId: String,
        val bodyBytes: ByteArray,
        val createdAt: Long,
    ) {
        var attempts = 0
    }

    private val queue = ArrayDeque<Item>()
    // The wake word is off only while the end is still being sent. Once that is given up
    // (rejected, tried often enough, or too old) nothing would ever turn it on again.
    @Volatile private var waitingFor: Item? = null
    val paused get() = waitingFor?.let { !expired(it, elapsedMs()) } == true

    private fun expired(item: Item, now: Long) = now - item.createdAt > 10 * 60_000L

    private fun prune(owner: String?, now: Long) {
        queue.removeIf { (owner != null && it.ownerKey != owner) || expired(it, now) }
        if (owner != null && waitingFor?.ownerKey != owner) waitingFor = null
    }

    @Synchronized fun retainOwner(owner: String) {
        prune(currentOwner() ?: owner, elapsedMs())
    }

    @Synchronized fun clear() {
        queue.clear()
        waitingFor = null
    }

    @Synchronized fun enqueue(owner: String, vmId: String, callId: String, body: ByteArray): Boolean {
        if (owner.isEmpty() || vmId.isBlank()) return false
        val now = elapsedMs()
        val live = currentOwner() ?: owner
        prune(live, now)
        if (live != owner) return false
        queue.removeIf { it.vmId == vmId && it.callId == callId }
        if (queue.size >= 4) queue.removeFirst()
        val item = Item(owner, vmId, callId, body, now)
        queue.addLast(item)
        waitingFor = item
        return true
    }

    @Synchronized fun snapshot(owner: String, vmId: String): List<Item> {
        prune(currentOwner(), elapsedMs())
        return queue.filter { it.ownerKey == owner && it.vmId == vmId }
    }

    @Synchronized fun hasPending(owner: String) = queue.any { it.ownerKey == owner }

    /**
     * True when listening goes on: the entry that paused it is settled or given up.
     * Only that exact entry can resume it, even after a replacement.
     */
    @Synchronized fun complete(item: Item, result: EndCallResult): Boolean {
        prune(currentOwner(), elapsedMs())
        if (result == EndCallResult.UNCONFIRMED && ++item.attempts < 3) return false
        queue.remove(item)
        if (waitingFor !== item) return false
        waitingFor = null
        return true
    }
}
