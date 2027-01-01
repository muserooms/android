package io.github.muserooms.notice.iphone

/**
 * Commands for the control point, written one at a time. A command the stack will not take now is tried again shortly,
 * a few times; a write that never completes is given up on ([onUnanswered]), so the commands after it still go.
 */
internal class AncsAsks(
    private val clock: AncsClock,
    /** The connection now, or null. */
    private val gatt: () -> AncsGatt?,
    private val note: (String) -> Unit,
    private val onUnanswered: () -> Unit,
) {
    private val asks = ArrayDeque<ByteArray>()
    private var asking = false
    /** Tries used for the command at the head of [asks] when the stack will not take it. */
    private var tries = 0
    /** The stack is busy: the next try comes by itself, and another command does not hurry it. */
    private var resting = false

    fun add(command: ByteArray) {
        asks.addLast(command)
        gatt()?.let(::next)
    }

    /** The phone confirmed the write: the next one may go. */
    fun written(g: AncsGatt) {
        clock.cancel(stuck)
        asking = false
        next(g)
    }

    /** The connection is gone, and what was to be asked over it. */
    fun reset() {
        clock.cancel(stuck)
        clock.cancel(again)
        asks.clear(); asking = false; resting = false; tries = 0
    }

    private fun next(g: AncsGatt) {
        if (asking || resting || g !== gatt()) return
        val ask = asks.firstOrNull() ?: return
        val cp = g.controlPoint() ?: run { asks.clear(); return }
        if (cp.write(ask)) {
            asks.removeFirst(); tries = 0; asking = true
            clock.cancel(stuck)
            clock.after(WRITE_WAIT_MS, stuck)
        } else if (++tries < TRIES) {
            resting = true
            clock.after(RETRY_MS, again)
        } else {
            note("a command was not taken; skipped")
            asks.removeFirst(); tries = 0
            next(g)
        }
    }

    private val again = Runnable {
        resting = false
        gatt()?.let(::next)
    }

    /** The phone never confirmed a write: go on with the next command, and drop a half answer. */
    private val stuck = Runnable {
        val g = gatt() ?: return@Runnable
        if (!asking) return@Runnable
        note("a command went unanswered")
        asking = false; onUnanswered()
        next(g)
    }

    private companion object {
        const val WRITE_WAIT_MS = 5_000L
        const val TRIES = 3
        const val RETRY_MS = 500L
    }
}
