package io.github.muserooms.phone

import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.phone.recording.CallRecordings

/** What the screens ask of the owner's phone. */
internal interface PhoneControls {
    /** Phone calls on the Echo Show itself, or null where it cannot carry their sound. */
    val echo: EchoPhone?
    /** The question whether to call someone, which Muse asks. */
    val callOut: CallOut
    /** The address of the phone the owner chose. */
    val address: String?
    /** The phones to choose from. */
    fun bonded(): List<BondedPhone>
    fun choose(phone: BondedPhone)
    /** Talk only while the chosen phone is connected. */
    fun setRequired(on: Boolean)
    fun setAutoConnect(on: Boolean)
    /** Whether this device can reach out to the phone by itself. */
    fun canReach(): Boolean
    fun setRecordCalls(on: Boolean)
    /** The calls recorded here; null before the app is ready. */
    val recorded: CallRecordings?
    /** The button on the call card: a word with Muse in the middle of a phone call. */
    fun talkToMuse()
}
