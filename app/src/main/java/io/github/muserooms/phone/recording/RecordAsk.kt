package io.github.muserooms.phone.recording

import io.github.muserooms.ask.OneQuestion
import io.github.muserooms.ask.OwnerQuestion
import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Muse turns the recording of every call on or off. On only with the owner's press on the screen: it concerns the
 * people they talk to, and nothing said or written to Muse may start it.
 */
internal object RecordAsk {
    class Question : OwnerQuestion<Boolean>()

    private const val WAIT_MS = 40_000L
    private val asking = OneQuestion<Boolean, Question>()
    val question: StateFlow<Question?> = asking.now

    suspend fun set(on: Boolean, isOn: Boolean, apply: (Boolean) -> Unit): JSONObject {
        if (on && !isOn) confirm()
        if (on != isOn) apply(on)
        return JSONObject().put("auto_record", on)
    }

    private suspend fun confirm() {
        when (asking.ask(Question(), WAIT_MS)) {
            true -> Unit
            false -> throw CommandFailure("declined", "The owner did not turn it on. Do not ask again unless they ask you to.")
            null -> throw CommandFailure("no_answer", "Nobody pressed オンにする on the Echo Show. Tell the owner it needs their press there.")
        }
    }
}
