package io.github.muserooms.phone

import io.github.muserooms.phone.recording.CallRecordings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** A phone that is set, connected and ready for calls until a test says otherwise. */
internal class FakeAskedPhone : AskedPhone {
    override var address: String? = "00:00:00:00:00:01"
    override var connected = true
    override val echo: EchoPhone? = null
    override var recordsCalls = false
    override var recorded: CallRecordings? = null
    override val callOut = CallOut(CoroutineScope(Dispatchers.Default))
    var problem: String? = null
    /** What the signal reads, one after the other; then it is gone. */
    val signal = ArrayDeque<Int>()
    var reached = 0
    val placed = mutableListOf<String>()

    override fun recordCalls(on: Boolean) { recordsCalls = on }
    override suspend fun reach() { reached++ }
    override suspend fun readSignal(): Int? = signal.removeFirstOrNull()
    override fun outProblem() = problem
    override fun place(digits: String) { placed += digits }
}
