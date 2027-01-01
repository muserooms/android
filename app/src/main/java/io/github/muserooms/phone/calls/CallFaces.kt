package io.github.muserooms.phone.calls

import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls

/**
 * Makes one picture of the call from its two sources: the phone's notifications know who is calling
 * ([phone]), and the hands-free connection knows where the call stands ([line]). A call on the
 * phone itself has no face here. Pure; call it from one thread.
 */
internal class CallFaces(
    private val clock: () -> Long,
    /** Runs a step after a delay. */
    private val later: (Long, () -> Unit) -> Unit,
    private val onChange: (CallFace?) -> Unit,
) {
    private var calls = PhoneCalls()
    private var line = HandsFreeState()
    private var muted = false
    private var caller = NOBODY
    /** The ring that became the call: its notice can outlast the call, and must not ring again. */
    private var answered: PhoneCaller? = null
    private var since: Long? = null
    /** The number the hands-free connection gave for [caller]; it changes when the owner switches between two calls. */
    private var number = ""
    /** Who rang while the owner talked, for when they take that call. */
    private var waiting: PhoneCaller? = null
    /** The others of this talk by their number, with when each began: the owner may go back to them. */
    private val others = HashMap<String, Pair<PhoneCaller, Long>>()
    /** When this ring began, or null. */
    private var ringSince: Long? = null
    private var face: CallFace? = null
    /** Raised by each change, so a step scheduled before it does nothing. */
    private var change = 0

    fun phone(now: PhoneCalls) {
        calls = now
        update()
    }

    fun line(now: HandsFreeState, muted: Boolean) {
        line = now
        this.muted = muted
        update()
    }

    private fun update() {
        val before = face
        if (line.active && since == null) {
            since = clock()
            answered = calls.ringing
        }
        if (calls.ringing != answered) answered = null
        val ringing = calls.ringing.takeIf { answered == null }
        learnWho(ringing, talking = before is CallFace.Talking)
        choose(before, rings = ringing != null || line.ringing)
        if (!line.active) { since = null; waiting = null; others.clear() }
        if (ringing == null && !line.ringing) ringSince = null
        if (face == null && ringing == null && !line.active) forget()
    }

    /** Who the call is with, from both sources. */
    private fun learnWho(ringing: PhoneCaller?, talking: Boolean) {
        if (talking && ringing != null) waiting = ringing
        if (line.active && talking && line.number.isNotEmpty() && number.isNotEmpty() && line.number != number) switch(line.number)
        if (line.number.isNotEmpty()) number = line.number
        // A second call that only rings while talking does not take over the name.
        if (!line.active && !talking) ringing?.let { caller = it }
        if (line.number.isNotEmpty() && (!talking || caller.number.isEmpty())) caller = caller.copy(number = line.number)
        // The phone's own notification knows best; it does not come for a call made from the phone.
        if (caller.name.isEmpty() && caller.number == line.number) caller = caller.copy(name = line.name)
    }

    /** What is shown after [before], now that the call stands as it does. */
    private fun choose(before: CallFace?, rings: Boolean) {
        val start = since
        when {
            line.active && line.soundHere && start != null -> show(CallFace.Talking(caller, start, muted))
            // The sound leaves a moment before a call ends, and for good when it moves to the phone.
            line.active && before is CallFace.Talking -> after(LEAVE_MS) { show(null) }
            before is CallFace.Talking -> end(before.caller, clock() - before.since)
            before is CallFace.Ended -> Unit
            // A call made on the phone, with its sound there, is the phone's own business.
            line.dialing && (line.soundHere || line.placedHere) -> show(CallFace.Calling(caller))
            before is CallFace.Calling && !line.active && !line.dialing -> end(before.caller, 0)
            line.active -> show(null)
            rings -> ring(first = before == null)
            else -> show(null)
        }
    }

    /** The ring can come before the name and the number, so the [first] picture waits a moment; a withheld number never comes. */
    private fun ring(first: Boolean) {
        val rang = ringSince ?: clock().also { ringSince = it }
        val wait = if (caller.name.isEmpty() && caller.number.isEmpty()) rang + WHO_MS - clock() else 0
        if (wait > 0 && first) after(wait, ::update) else show(CallFace.Ringing(caller, line.connected))
    }

    /** The owner took the call that waited, or went back to the first one. */
    private fun switch(to: String) {
        since?.let { others[number] = caller to it }
        val known = others[to]
        caller = known?.first ?: (waiting ?: NOBODY).copy(number = to)
        since = known?.second ?: clock()
        waiting = null
    }

    private fun forget() {
        caller = NOBODY
        number = ""
    }

    /** Tells for a moment that the call is over. */
    private fun end(who: PhoneCaller, lastedMs: Long) {
        show(CallFace.Ended(who, lastedMs))
        after(ENDED_MS) {
            face = null
            forget()
            onChange(null)
            update()
        }
    }

    private fun show(next: CallFace?) {
        change++
        if (next == face) return
        face = next
        onChange(next)
    }

    private fun after(ms: Long, step: () -> Unit) {
        val mine = ++change
        later(ms) { if (mine == change) step() }
    }

    companion object {
        private val NOBODY = PhoneCaller("")
        const val WHO_MS = 1_000L
        const val LEAVE_MS = 700L
        const val ENDED_MS = 2_000L
    }
}
