package io.github.muserooms.wake

import io.github.muserooms.ask.OneQuestion
import io.github.muserooms.ask.OwnerQuestion
import kotlinx.coroutines.flow.StateFlow

/** What only a press on the screen decides about the owner's wake word: nothing said or written to Muse can. One question at a time. */
internal object WakeAsk {
    enum class What {
        /** May the recordings of the owner's voice go to Muse? */
        SEND,
        /** Shall the learned word be the wake word? */
        USE,
    }

    class Question(val what: What, val phrase: String) : OwnerQuestion<Boolean>()

    private val asking = OneQuestion<Boolean, Question>()
    val question: StateFlow<Question?> = asking.now

    /** Null when nobody pressed anything for [waitMs], when something took the question away, or when another one shows. */
    suspend fun ask(what: What, phrase: String, waitMs: Long): Boolean? = asking.ask(Question(what, phrase), waitMs) { null }
}
