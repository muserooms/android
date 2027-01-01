package io.github.muserooms.phone

import io.github.muserooms.phone.recording.CallRecordings

/** The owner's phone, as far as Muse's commands and the sensor log ask something of it. [OwnerPhone] is the real one. */
internal interface AskedPhone {
    /** The phone set on this Echo Show; null when none is. */
    val address: String?
    val connected: Boolean
    /** Phone calls on the Echo Show itself, or null where it cannot carry their sound. */
    val echo: EchoPhone?
    /** Every call is recorded. */
    val recordsCalls: Boolean
    fun recordCalls(on: Boolean)
    /** The calls recorded here; null before the app is ready. */
    val recorded: CallRecordings?
    /** Makes sure there is a signal to read, if the iPhone answers within a few seconds. */
    suspend fun reach()
    /** How strong its signal is, in dBm; null when there is none to read. */
    suspend fun readSignal(): Int?
    /** The calls Muse makes for the owner, each after a yes. */
    val callOut: CallOut
    /** Why no call can be made now, in words for Muse; null when one can. */
    fun outProblem(): String?
    /** Ends the conversation with Muse and calls [digits]. */
    fun place(digits: String)
}
