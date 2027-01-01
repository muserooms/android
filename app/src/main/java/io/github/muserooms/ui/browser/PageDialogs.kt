package io.github.muserooms.ui.browser

import android.app.Activity
import android.text.method.ScrollingMovementMethod
import io.github.muserooms.R
import io.github.muserooms.ui.settings.MuseCards

/** A page's own question, which it waits for: its `alert`, `confirm` or `prompt`, or whether to leave it. */
internal class PageQuestion(val kind: Kind, val site: String, val message: String, val preset: String = "", private val onAnswer: (String?) -> Unit) {
    enum class Kind { ALERT, CONFIRM, PROMPT, LEAVE }

    private var answered = false

    /** [text]: what was typed, or anything for a yes; null for a no. Only the first answer counts. */
    fun answer(text: String?) {
        if (answered) return
        answered = true
        onAnswer(text)
    }
}

/** Shows the pages' questions as cards. Android's own dialogs would stay when the browser closes, also over a phone call. */
internal class PageDialogs(private val activity: Activity, private val cards: MuseCards) {
    /** Returns what takes the card away, which is a no. */
    fun ask(question: PageQuestion): () -> Unit {
        val card = cards.card(620)
        val leave = question.kind == PageQuestion.Kind.LEAVE
        // Always the site's name: its words must not pass for the app's.
        card.text(if (leave) activity.getString(R.string.browser_leave_title) else activity.getString(R.string.browser_page_says, question.site), 22, bold = true)
        val words = if (leave) activity.getString(R.string.browser_leave_lead) else question.message.take(MAX_WORDS)
        if (words.isNotBlank()) card.text(words, 19, 0xD9FFFFFF.toInt(), top = 14).apply {
            maxLines = MAX_LINES
            movementMethod = ScrollingMovementMethod()
        }
        val field = if (question.kind == PageQuestion.Kind.PROMPT) card.field() else null
        field?.apply { setText(question.preset); setSelection(text.length) }
        fun yes() { question.answer(field?.text?.toString().orEmpty()); card.dialog.dismiss() }
        field?.setOnEditorActionListener { _, _, _ -> yes(); true }
        val ok = card.button(activity.getString(if (leave) R.string.browser_leave else android.R.string.ok), true) { yes() }
        if (question.kind == PageQuestion.Kind.ALERT) card.buttons(ok)
        else card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { card.dialog.dismiss() }, ok)
        card.dialog.setOnDismissListener { question.answer(null) }
        card.show(cancelable = true)
        // The answer first: the page may be gone by the time the dialog tells that it closed.
        return { question.answer(null); card.dialog.dismiss() }
    }

    private companion object {
        const val MAX_WORDS = 2_000
        const val MAX_LINES = 6
    }
}
