package io.github.muserooms.talk

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.EndReason
import io.github.muserooms.muse.protocol.CallSilenceTimer
import io.github.muserooms.muse.protocol.RealtimeCall
import kotlinx.coroutines.Job

/**
 * The conversation with Muse that is on now. Each one gets a number ([gen]) when it starts, and whatever acts for it
 * names that number: what comes late from an earlier conversation changes nothing. Starting, hanging up and
 * ending by itself come one after the other under one lock.
 */
internal class ActiveCall(private val elapsedMs: () -> Long = SystemClock::elapsedRealtime) {
    /** What a hang-up took: [job] runs the conversation, [session] is there once Muse was reached. */
    class Stopped(val wasActive: Boolean, val job: Job?, val session: RealtimeCall?)

    private val lock = Any()
    private var nextGen: Long = 0L
    /** The number of the conversation that is on; 0 when none is. */
    @Volatile
    var gen: Long = 0L
        private set
    /** The pairing it runs with. */
    @Volatile
    var ownerKey: String = ""
        private set
    private var job: Job? = null
    @Volatile
    private var closingJob: Job? = null
    @Volatile private var closingSinceMs = 0L
    @Volatile private var lastStop: Pair<Long, EndReason>? = null
    @Volatile
    var session: RealtimeCall? = null
        private set
    /** The silence timer of the call on now, so Muse's call can hold it while it waits for the answer. */
    @Volatile var silenceTimer: CallSilenceTimer? = null

    val active: Boolean
        get() = gen != 0L

    fun isOn(call: Long): Boolean =
        call != 0L && gen == call

    /** Starts one for [owner] and returns its number, or 0 when another is on or still closing, or [arm] refuses. */
    fun begin(owner: String, arm: () -> Boolean): Long = synchronized(lock) {
        if (gen != 0L || closingHolds()) return 0L
        if (!arm()) return 0L
        val call = ++nextGen
        gen = call
        ownerKey = owner
        call
    }

    /** [launched] runs [call]; it is cancelled when that was hung up in the meantime. */
    fun attach(call: Long, launched: Job) = synchronized(lock) {
        if (gen == call) {
            job = launched
        } else {
            launched.cancel()
        }
    }

    /** Runs [on] while [call] is on, else [off], with no hang-up in between. */
    fun choose(call: Long, on: () -> Unit, off: () -> Unit): Boolean = synchronized(lock) {
        val still = isOn(call)
        if (still) on() else off()
        still
    }

    /** Hands over the session of [call] for hanging up and speaking over Muse; false when the call is over. */
    fun connect(call: Long, session: RealtimeCall): Boolean = synchronized(lock) {
        if (!isOn(call)) return false
        this.session = session
        true
    }

    /** The session of [call] failed; another may follow. */
    fun disconnect(call: Long) = synchronized(lock) {
        if (isOn(call)) {
            session = null
        }
    }

    /** Takes the conversation down because of [reason]; null when [expected] is not on any more. [shown]: the screen still shows one. */
    fun stop(expected: Long?, reason: EndReason, shown: () -> Boolean): Stopped? = synchronized(lock) {
        if (expected != null && gen != expected) return null
        if (gen == 0L && !shown()) return Stopped(false, null, null)
        if (gen != 0L) lastStop = gen to reason
        val stopped = Stopped(true, job, session)
        clear()
        stopped
    }

    /** Why [call] was hung up; null when it was not. */
    fun whyStopped(call: Long): EndReason? = lastStop?.takeIf { it.first == call }?.second

    /** [call] ended by itself; false when it was hung up before. */
    fun finish(call: Long): Boolean = synchronized(lock) {
        if (gen != call) return false
        clear()
        true
    }

    private fun clear() {
        gen = 0L
        ownerKey = ""
        // None while the screen waits for the next chat: the one before it may still be closing.
        if (job != null) {
            closingJob = job
            closingSinceMs = elapsedMs()
        }
        job = null
        session = null
    }

    fun forgetOwner() { ownerKey = "" }

    /** Whether the last conversation is still closing and holds back the next one and the wake word. */
    fun closingHolds(): Boolean {
        val now = elapsedMs()
        val holds = closingHolds(closingJob, closingSinceMs, now)
        if (!holds && closingJob?.isCompleted == false && closingSinceMs != 0L) {
            Log.w(TAG, "The last call is still closing after ${now - closingSinceMs} ms; not waiting for it")
            CallDiagnostics.note("call close abandoned")
            closingSinceMs = 0L
        }
        return holds
    }

    internal companion object {
        private const val TAG = "MuseRooms"
        const val POST_HANGUP_GUARD_MS = 1_000L
        private const val CLOSING_HOLD_MS = 8_000L
        /** By now the last call holds back no other, however slowly it closes. */
        const val CLOSED_BY_MS = CLOSING_HOLD_MS + POST_HANGUP_GUARD_MS

        /**
         * Whether the last call is still closing in a way that should hold the next one back. A call
         * normally closes in a second or two; one stuck in a network wait (a name lookup cannot be
         * interrupted) stops holding back after [CLOSING_HOLD_MS], so the wake word and taps work again.
         */
        fun closingHolds(job: Job?, sinceMs: Long, nowMs: Long): Boolean =
            job?.isCompleted == false && nowMs - sinceMs < CLOSING_HOLD_MS
    }
}
