package io.github.muserooms.ui.settings

import android.app.Activity
import android.app.Dialog
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.phone.CallOut
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.FlowRow
import io.github.muserooms.ui.common.MuseCard
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.common.ShortScroll
import io.github.muserooms.ui.common.label
import io.github.muserooms.widget.WidgetControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The questions with three answers: what Muse may read, and the hosts a widget may reach.
 * [pickerOpen]: a list of the settings shows; [onAsked]: a question came up.
 */
internal class OwnerQuestions(
    private val activity: Activity, private val cards: MuseCards, private val owner: OwnerGate, private val pad: PinPad,
    private val scope: CoroutineScope, private val state: StateFlow<MuseRoomsUiState>, private val widgets: WidgetControls, private val callOut: CallOut, private val ask: OwnerAsk,
    private val pickerOpen: () -> Boolean, private val onAsked: () -> Unit,
) {
    private var readsDialog: Dialog? = null
    private var hostsDialog: Dialog? = null

    /**
     * Muse wants to read the iPhone's notices, calls or contacts: the owner says yes this time, yes for good, or no,
     * here or by voice ([OwnerAsk.answerByVoice]). The card goes when the question does.
     */
    fun askMuseReads(question: MuseReadGate.Question?) {
        pad.drop(question)
        // The card of an earlier question would answer that one.
        readsDialog?.dismiss()
        readsDialog = null
        if (question == null) return
        lateinit var dialog: Dialog
        val (title, lead) = when (question.what) {
            MuseReads.NOTICES -> activity.getString(R.string.dialog_muse_reads_title) to activity.getString(R.string.dialog_muse_reads_lead)
            MuseReads.CALLS -> activity.getString(R.string.dialog_muse_calls_title) to activity.getString(R.string.dialog_muse_calls_lead)
            MuseReads.CONTACTS -> activity.getString(R.string.dialog_muse_contacts_title) to activity.getString(R.string.dialog_muse_contacts_lead, question.detail)
            MuseReads.NEARBY -> activity.getString(R.string.dialog_muse_nearby_title) to
                activity.getText(if (question.detail == Sensors.LOG) R.string.dialog_muse_nearby_lead_log else R.string.dialog_muse_nearby_lead)
            MuseReads.LIGHT -> activity.getString(R.string.dialog_muse_light_title) to
                activity.getText(if (question.detail == Sensors.LOG) R.string.dialog_muse_light_lead_log else R.string.dialog_muse_light_lead)
            MuseReads.RECORDINGS -> activity.getString(R.string.dialog_muse_recording_title) to activity.getString(R.string.dialog_muse_recording_lead, question.detail)
        }
        dialog = ownerQuestion(title, lead,
            onDismiss = { if (readsDialog === dialog) readsDialog = null; askWidgetHosts() },
            question = question, onPinLeft = { byOwner -> question.answer(if (byOwner) OwnerAsk.Answer.DENY else null) }) { question.answer(it) }
        readsDialog = dialog
    }

    /**
     * A question for the owner with three answers: no, yes this time, yes from now on. Words said
     * in a conversation answer it too ([OwnerAsk]). A yes on the screen goes through [OwnerGate.withOwner];
     * a yes said aloud counts only when no PIN is needed then, as anyone in the room can speak.
     */
    private fun ownerQuestion(
        title: String, lead: CharSequence, extra: ((MuseCard) -> View)? = null, onDismiss: () -> Unit = {},
        question: Any? = null, onPinLeft: (byOwner: Boolean) -> Unit = {}, onAnswer: (OwnerAsk.Answer) -> Unit,
    ): Dialog {
        val card = cards.card(680)
        var answered = false
        val voice: (OwnerAsk.Answer) -> Unit = { a ->
            if (!answered && (a == OwnerAsk.Answer.DENY || owner.trusted())) {
                answered = true
                card.dialog.dismiss()
                onAnswer(a)
            }
        }
        fun tap(a: OwnerAsk.Answer) {
            if (answered) return
            answered = true
            // The PIN pad covers the screen, so this card closes first.
            card.dialog.dismiss()
            if (a == OwnerAsk.Answer.DENY) onAnswer(a) else owner.withOwner(question, onPinLeft) { onAnswer(a) }
        }
        card.text(title, 26, bold = true)
        card.text(lead, 19, 0xD9FFFFFF.toInt(), top = 14)
        extra?.let { card.body.addView(it(card), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = card.s(8) }) }
        card.text(activity.getText(R.string.dialog_owner_ask_voice), 17, 0x99FFFFFF.toInt(), top = 18)
        card.buttons(
            card.button(activity.getString(R.string.dialog_owner_ask_deny), false) { tap(OwnerAsk.Answer.DENY) },
            card.button(activity.getString(R.string.dialog_owner_ask_once), false) { tap(OwnerAsk.Answer.ONCE) },
            card.button(activity.getString(R.string.dialog_owner_ask_always), true) { tap(OwnerAsk.Answer.ALWAYS) },
        )
        ask.voiceTarget = voice
        card.dialog.setOnDismissListener { if (ask.voiceTarget === voice) ask.voiceTarget = null; onDismiss() }
        return card.show(cancelable = false).also { onAsked() }
    }

    /**
     * Asks the owner about hosts a widget wants to reach, one widget at a time, outside calls.
     * The answer holds for that widget only.
     */
    fun askWidgetHosts() {
        val st = state.value
        // It has time: not into a rest that the owner chose, but once they are back.
        if (st.callFace != null || st.museCalling || st.museConnecting || st.resting && !st.restListens) return
        if (hostsDialog?.isShowing == true || readsDialog?.isShowing == true || callOut.card.value != null || pickerOpen() || pad.isOpen) return
        val w = widgets.widgets.value.firstOrNull { it.hosts.pending.isNotEmpty() } ?: return
        val hosts = w.hosts.pending
        lateinit var dialog: Dialog
        dialog = ownerQuestion(
            activity.getString(R.string.dialog_widget_hosts_title), activity.getString(R.string.dialog_widget_hosts_lead, w.name),
            extra = { card ->
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    val chips = FlowRow(activity, card.s(10)).apply { hosts.forEach { h -> addView(card.chip(h)) } }
                    // More than fits scrolls, or the buttons would be off the screen.
                    addView(ShortScroll(activity, most = card.s(TWO_ROWS), whenMore = card.s(ROW_AND_A_HALF)).apply { addView(chips) }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = card.s(10) })
                    addView(activity.label(activity.getText(R.string.dialog_widget_hosts_note), card.s(17)).apply {
                        gravity = Gravity.START; setTextColor(0x99FFFFFF.toInt())
                    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = card.s(18) })
                }
            },
            onDismiss = { if (hostsDialog === dialog) hostsDialog = null },
        ) { a ->
            scope.launch(Dispatchers.IO) {
                widgets.decideHosts(w.name, hosts, a != OwnerAsk.Answer.DENY, once = a == OwnerAsk.Answer.ONCE)
            }
        }
        hostsDialog = dialog
    }

    fun dismissHosts() {
        hostsDialog?.dismiss()
    }

    private companion object {
        const val TWO_ROWS = 106
        const val ROW_AND_A_HALF = 78
    }
}
