package io.github.muserooms.phone.calls

import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls

/**
 * The phone's notice of a ring can outlast the call that came of it. So a ring that was answered counts no more, for as long
 * as its notice stays; another one does. Every part of the app gets the calls from here, and sees the same. Pure.
 */
internal class AnsweredRing {
    /** More than one when somebody rang during the call and was taken, too. */
    private val answered = HashSet<PhoneCaller>()
    private var active = false
    /** The other end of the call; empty when not known. */
    private var number = ""

    /** The calls by the notices alone, [noticed], without the ring that became the call on the [line]. */
    fun without(noticed: PhoneCalls, line: HandsFreeState): PhoneCalls {
        val switched = line.active && !line.ringing && number.isNotEmpty() && line.number.isNotEmpty() && line.number != number
        if (line.active && !active || switched) noticed.ringing?.let(answered::add)
        active = line.active
        number = line.number
        // Not already when another one rings: that one can go and leave the notice of the answered one.
        if (noticed.ringing == null) answered.clear()
        return if (noticed.ringing in answered) noticed.copy(ringing = null) else noticed
    }
}
