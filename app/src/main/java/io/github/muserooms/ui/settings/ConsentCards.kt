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
        var pressed = false
        // Only the button says no: a phone call takes the card away too, and a no deletes the recordings.
        card.dialog.setOnDismissListener { if (!pressed) question.answer(null) }
        card.text(activity.getString(if (send) R.string.wake_send_title else R.string.wake_use_title, question.phrase), 26, bold = true)
        card.text(activity.getString(if (send) R.string.wake_send_lead else R.string.wake_use_lead, question.phrase), 20, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { question.answer(false); card.dialog.dismiss() },
            card.button(activity.getString(if (send) R.string.wake_send_yes else R.string.wake_use_yes), true) {
                pressed = true
                card.dialog.dismiss()
                owner.withOwner(question, onLeft = { question.answer(null) }) { question.answer(true) }
            })
        card.show(cancelable = false)
        onAsked()
    }

    private var recordCallsDialog: Dialog? = null

    /** Recording touches the other person too: said before it is turned on. */
    fun askRecordCalls() {
        if (recordCallsDialog?.isShowing == true) return
        val card = cards.card(680)
        recordCallsDialog = card.dialog
        var pressed = false
        fun answer(on: Boolean?) { RecordAsk.question.value?.let { it.answer(on) } }
        // The owner put it away: no. Something else did, as a phone call: no answer. After the press the PIN may still be asked for.
        card.dialog.setOnCancelListener { answer(false) }
        card.dialog.setOnDismissListener { if (!pressed) answer(null) }
        card.text(activity.getString(R.string.dialog_record_calls_title), 26, bold = true)
        card.text(activity.getString(R.string.dialog_record_calls_lead), 20, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { card.dialog.cancel() },
            card.button(activity.getString(R.string.dialog_record_calls_on), true) {
                // Muse's question sets it itself.
                val question = RecordAsk.question.value
                pressed = true
                card.dialog.dismiss()
                owner.withOwner(question, onLeft = { byOwner -> question?.let { it.answer(if (byOwner) false else null) } }) {
                    if (question != null) question.answer(true) else phone.setRecordCalls(true)
                }
            })
        card.show(cancelable = true)
        onAsked()
    }

    fun dismissRecordCalls() {
        recordCallsDialog?.dismiss()
    }
}
