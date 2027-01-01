package io.github.muserooms.ui.settings

import android.app.Dialog

/**
 * The owner's answer on the card of a question; the first one counts. The pad for the passcode covers the screen, so the
 * card goes before it. When something else takes the card or the pad away, as a phone call, [answer] gets null: the owner
 * has said neither yes nor no.
 */
internal class CardAnswer<Q : Any, A : Any>(
    private val dialog: Dialog,
    private val owner: OwnerGate,
    /** What is asked. Looked up when the answer comes: the card for recording calls also opens from the settings. */
    private val question: () -> Q?,
    /** What it says when the owner closes the pad. */
    private val padClosed: A? = null,
    private val onGone: () -> Unit = {},
    private val answer: (Q?, A?) -> Unit,
) {
    private var answered = false

    init {
        dialog.setOnDismissListener {
            onGone()
            if (!answered) { answered = true; answer(question(), null) }
        }
    }

    /** A no, or an answer said aloud: it needs no passcode. */
    fun give(a: A) = once { q -> answer(q, a) }

    /** A yes by a press. */
    fun allow(a: A) = once { q -> owner.withOwner(q, onLeft = { byOwner -> answer(q, if (byOwner) padClosed else null) }) { answer(q, a) } }

    private fun once(then: (Q?) -> Unit) {
        if (answered) return
        answered = true
        val asked = question()
        dialog.dismiss()
        then(asked)
    }
}
