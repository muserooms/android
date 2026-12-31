package io.github.muserooms.ui.call

import io.github.muserooms.state.CallFace

/**
 * Tells when a call comes and goes, from the faces it shows. Its card must be in view when it comes, so what
 * lies over it is closed then, and only then: what the owner opens during a call stays open.
 */
internal class CallArrival {
    enum class Step { NONE, COMES, ENDS }

    private var last: CallFace? = null

    fun follow(face: CallFace?): Step {
        val before = last
        last = face
        return when {
            face == null -> if (before == null) Step.NONE else Step.ENDS
            before == null -> Step.COMES
            // Another call, during the last one or right after it.
            face is CallFace.Ringing && before !is CallFace.Ringing -> Step.COMES
            else -> Step.NONE
        }
    }
}
