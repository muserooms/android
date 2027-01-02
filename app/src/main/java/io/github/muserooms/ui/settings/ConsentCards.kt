package io.github.muserooms.ui.settings

import android.app.Activity
import android.app.Dialog
import io.github.muserooms.R
import io.github.muserooms.phone.PhoneControls
import io.github.muserooms.phone.recording.RecordAsk
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.wake.WakeAsk

/** What starts only with a press on the screen: the owner's own wake word, and recording calls. [onAsked]: a question came up. */
internal class ConsentCards(
    private val activity: Activity, private val cards: MuseCards, private val owner: OwnerGate,
    private val phone: PhoneControls, private val onAsked: () -> Unit,
) {
    private var wakeAskDialog: Dialog? = null

    /** The owner's voice goes to Muse, or their own wake word comes into use, only with a press here. */
    fun askWakeWord(question: WakeAsk.Question?) {
        wakeAskDialog?.dismiss()
        wakeAskDialog = null
        if (question == null) return
        val send = question.what == WakeAsk.What.SEND
        val card = cards.card(680)
        wakeAskDialog = card.dialog
        // Only the button says no, as a no deletes the recordings.
        val answers = CardAnswer(card.dialog, owner, { question }) { q, yes: Boolean? -> q?.answer(yes) }
        card.text(activity.getString(if (send) R.string.wake_send_title else R.string.wake_use_title, question.phrase), 26, bold = true)
        card.text(activity.getString(if (send) R.string.wake_send_lead else R.string.wake_use_lead, question.phrase), 20, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { answers.give(false) },
            card.button(activity.getString(if (send) R.string.wake_send_yes else R.string.wake_use_yes), true) { answers.allow(true) })
        card.show(cancelable = false)
        onAsked()
    }

    private var recordCallsDialog: Dialog? = null

    /** Recording touches the other person too: said before it is turned on. */
    fun askRecordCalls() {
        if (recordCallsDialog?.isShowing == true) return
        val card = cards.card(680)
        recordCallsDialog = card.dialog
        // Muse's question sets it itself; without one it was asked for in the settings.
        val answers = CardAnswer(card.dialog, owner, { RecordAsk.question.value }, padClosed = false) { question, on: Boolean? ->
            if (question != null) question.answer(on) else if (on == true) phone.setRecordCalls(true)
        }
        // The owner put it away.
        card.dialog.setOnCancelListener { answers.give(false) }
        card.text(activity.getString(R.string.dialog_record_calls_title), 26, bold = true)
        card.text(activity.getString(R.string.dialog_record_calls_lead), 20, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { card.dialog.cancel() },
            card.button(activity.getString(R.string.dialog_record_calls_on), true) { answers.allow(true) })
        card.show(cancelable = true)
        onAsked()
    }

    fun dismissRecordCalls() {
        recordCallsDialog?.dismiss()
    }
}
