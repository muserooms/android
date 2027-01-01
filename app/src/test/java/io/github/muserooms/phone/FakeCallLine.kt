package io.github.muserooms.phone

/** A phone that is connected and has no call, until a test says otherwise. What is asked of it is written to [steps]. */
internal class FakeCallLine(private val steps: MutableList<String> = mutableListOf()) : CallLine {
    override var connected = true
    override var calls = 0
    override var ringing = false
    override var talking = false
    override var held = false
        set(on) { field = on; steps += if (on) "hold" else "go on" }
    override var muted = false
        set(on) { field = on; steps += if (on) "mute" else "unmute" }
    override var recording = false
        set(on) { field = on; steps += if (on) "record" else "stop recording" }
    override var loudness = 0.5f
    /** What the phone does when it is asked to end a call. */
    var onEnd = {}
    override fun turn(up: Boolean) { steps += if (up) "louder" else "quieter" }
    override fun dial(digits: String) { steps += "dial $digits" }
    override fun answer() { steps += "answer" }
    override fun decline() { steps += "decline"; onEnd() }
    override fun hangUp() { steps += "end phone call"; onEnd() }
    override fun moveToPhone() { steps += "to the phone" }
}
