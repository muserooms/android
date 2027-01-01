package io.github.muserooms.phone

import io.github.muserooms.muse.protocol.CommandFailure

/** The Echo Show as the phone's hands-free: what the screen, Muse and the rest of the app do with a call. [EchoPhone] is the real one. */
internal interface CallLine {
    /** The phone can be called through. */
    val connected: Boolean
    /** How many calls there are, with those on hold or waiting. */
    val calls: Int
    /** A call comes in. */
    val ringing: Boolean
    /** The owner talks through the Echo Show now. */
    val talking: Boolean
    /** The call waits while the owner talks to Muse. */
    var held: Boolean
    var muted: Boolean
    /** This call is recorded now. */
    var recording: Boolean
    /** How loud the caller is, from 0 to 1. */
    val loudness: Float
    /** One step of the volume keys. */
    fun turn(up: Boolean)
    fun dial(digits: String)
    fun answer()
    fun decline()
    fun hangUp()
    /** The sound goes back to the phone; the call goes on there. */
    fun moveToPhone()

    companion object {
        /** In words for Muse, where there is no line. */
        const val NONE = "This Echo Show is not set up for phone calls."
        fun none() = CommandFailure("unavailable", NONE)
    }
}
