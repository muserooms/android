package io.github.muserooms.wake

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull

/** What only a press on the screen decides about the owner's wake word: nothing said or written to Muse can. One question at a time. */
internal object WakeAsk {
    enum class What {
        /** May the recordings of the owner's voice go to Muse? */
        SEND,
        /** Shall the learned word be the wake word? */
        USE,
    }

    class Question(val what: What, val phrase: String) { internal val answer = CompletableDeferred<Boolean?>() }

    private val _question = MutableStateFlow<Question?>(null)
    val question: StateFlow<Question?> = _question

    /** [yes]: null when the question went without a press, for example under a phone call. Only the first answer counts. */
    fun answer(q: Question, yes: Boolean?) { q.answer.complete(yes) }

    /** Null when nobody pressed anything for [waitMs], when something took the question away, or when another one shows. */
    suspend fun ask(what: What, phrase: String, waitMs: Long): Boolean? {
        val q = Question(what, phrase)
        if (!_question.compareAndSet(null, q)) return null
        return try { withTimeoutOrNull(waitMs) { q.answer.await() } } finally { _question.compareAndSet(q, null) }
    }
}
