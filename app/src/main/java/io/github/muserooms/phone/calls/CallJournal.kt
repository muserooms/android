package io.github.muserooms.phone.calls

import io.github.muserooms.notice.NoticeApp
import io.github.muserooms.notice.iphone.Ancs
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.state.PhoneCalls

/** One phone call, for the history. */
internal data class CallRecord(
    /** When it began to ring, or was made, in epoch milliseconds. */
    val at: Long,
    /** What the phone's notification said of it, or null when only the hands-free connection told. */
    val notice: PhoneNotice?,
    val number: String,
    val outcome: Outcome,
    /** Talked through the Echo Show, not on the phone. */
    val here: Boolean = false,
    val talkMs: Long = 0,
) {
    enum class Outcome { ANSWERED, NOT_ANSWERED, OUTGOING, UNKNOWN }
}

/**
 * Follows the phone's calls and hands on each one when it is over ([keep]). Knows them from the same
 * two sources as [CallFaces]: the notifications ([seen], [follow]'s first) and the hands-free
 * connection. Pure; call it from one thread.
 */
internal class CallJournal(
    /** Epoch milliseconds. */
    private val clock: () -> Long,
    /** Runs a step after a delay. */
    private val later: (Long, () -> Unit) -> Unit,
    private val keep: (CallRecord) -> Unit,
) {
    private class Call(val at: Long) {
        var notice: PhoneNotice? = null
        var number = ""
        var rang = false
        /** The hands-free connection saw it ring, so it would have seen an answer too. */
        var rangOnLine = false
        /** Whether the owner made the call, once the hands-free connection tells. */
        var outgoing: Boolean? = null
        var talking = false
        var talkedFrom: Long? = null
        var talkedTo = 0L
        var hereFrom: Long? = null
        var here = false
    }

    private var call: Call? = null
    private var busy = false
    /** Raised by each change, so a close scheduled before it does nothing. */
    private var change = 0

    /** [noticed]: the calls by the notifications alone. */
    fun follow(noticed: PhoneCalls, line: HandsFreeState) {
        val now = noticed.with(line)
        val time = clock()
        change++
        // The ring goes a moment before the answered call comes; a new ring after that is a new call.
        if (!busy && now.ringing != null && !now.talking) close()
        busy = now.busy
        val c = call ?: if (busy) Call(time).also { call = it } else return
        if (now.ringing != null && c.talkedFrom == null) c.rang = true
        if (line.ringing) c.rangOnLine = true
        if (line.active) c.outgoing = line.outgoing else if (line.dialing) c.outgoing = true
        if (c.number.isEmpty()) c.number = line.number
        if (now.talking && c.talkedFrom == null) c.talkedFrom = time
        if (now.talking || c.talking) c.talkedTo = time
        c.talking = now.talking
        followSound(c, line.active && line.soundHere, time)
        if (!busy) {
            val mine = change
            later(GAP_MS) { if (mine == change) close() }
        }
    }

    /** The phone's notification of a call, after [follow] was told of it. */
    fun seen(n: PhoneNotice) {
        val c = call
        val known = c?.notice
        when {
            c == null -> keep(CallRecord(clock(), n, "", CallRecord.Outcome.UNKNOWN))
            known == null -> c.notice = n
            // A second call beside the first: what comes of it cannot be told apart.
            Ancs.isRinging(n.category) && n.uid != known.uid && !known.sameCall(n) -> keep(CallRecord(clock(), n, "", CallRecord.Outcome.UNKNOWN))
        }
    }

    /** The phone gives its notices new numbers when they move to its other link. */
    private fun PhoneNotice.sameCall(n: PhoneNotice) = app == n.app && title == n.title && subtitle == n.subtitle

    /** The sound can pass by here for a moment when the call is answered on the phone. */
    private fun followSound(c: Call, here: Boolean, time: Long) {
        val from = c.hereFrom
        if (here) { if (from == null) c.hereFrom = time; return }
        if (from != null && time - from >= HERE_MS) c.here = true
        c.hereFrom = null
    }

    private fun close() {
        val c = call ?: return
        call = null
        // A check of the screen or the sound, not a call.
        if (c.notice == null && c.number.isEmpty() && !c.rangOnLine) return
        val from = c.talkedFrom
        val outcome = when {
            // Answered at once, a call may never be seen ringing.
            // Nobody picked up a call the owner made: made all the same.
            from != null || c.outgoing == true -> if (c.outgoing ?: !c.rang) CallRecord.Outcome.OUTGOING else CallRecord.Outcome.ANSWERED
            // Another app's call says nothing when it is answered.
            c.rangOnLine || c.notice?.app == NoticeApp.IPHONE_PHONE -> CallRecord.Outcome.NOT_ANSWERED
            else -> CallRecord.Outcome.UNKNOWN
        }
        keep(CallRecord(c.at, c.notice, c.number, outcome, c.here, if (from == null) 0 else c.talkedTo - from))
    }

    companion object {
        const val GAP_MS = 3_000L
        const val HERE_MS = 2_000L
    }
}
