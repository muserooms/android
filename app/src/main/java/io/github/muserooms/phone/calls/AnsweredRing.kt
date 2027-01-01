package io.github.muserooms.phone.calls

import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls

/**
 * The phone's notice of a ring can outlast the call that came of it. So a ring that was answered counts no more, for as long
 * as its notice stays; another one does. Every part of the app gets the calls from here, and sees the same. Pure.
 */
internal class AnsweredRing {
    private var answered: PhoneCaller? = null
    private var active = false

    /** The calls by the notices alone, [noticed], without the ring that became the call on the [line]. */
    fun without(noticed: PhoneCalls, line: HandsFreeState): PhoneCalls {
        if (line.active && !active) answered = noticed.ringing
        active = line.active
        if (noticed.ringing != answered) answered = null
        return if (answered == null) noticed else noticed.copy(ringing = null)
    }
}
