package io.github.muserooms.phone

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Muse turns the recording of every call on or off. On only with the owner's press on the screen: it concerns the
 * people they talk to, and nothing said or written to Muse may start it.
 */
internal object RecordAsk {
    class Question { internal val answer = CompletableDeferred<Boolean?>() }

    private const val WAIT_MS = 40_000L
    private val _question = MutableStateFlow<Question?>(null)
    val question: StateFlow<Question?> = _question

    /** The owner's answer to [q], and to no other; null when it went without one, for example under a phone call. */
    fun answer(q: Question, on: Boolean?) { q.answer.complete(on) }

    suspend fun set(on: Boolean, isOn: Boolean, apply: (Boolean) -> Unit): JSONObject {
        if (on && !isOn) confirm()
        if (on != isOn) apply(on)
        return JSONObject().put("auto_record", on)
    }

    private suspend fun confirm() {
        val q = Question()
        if (!_question.compareAndSet(null, q)) throw CommandFailure("busy", "The owner is already being asked. Wait for that answer.")
        val yes = try { withTimeoutOrNull(WAIT_MS) { q.answer.await() } } finally { _question.compareAndSet(q, null) }
        when (yes) {
            true -> Unit
            false -> throw CommandFailure("declined", "The owner did not turn it on. Do not ask again unless they ask you to.")
            null -> throw CommandFailure("no_answer", "Nobody pressed オンにする on the Echo Show. Tell the owner it needs their press there.")
        }
    }
}
