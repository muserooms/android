package io.github.muserooms.ui.call

import android.app.Activity
import android.app.Dialog
import io.github.muserooms.R
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.CallFailure.Why
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.ui.common.PerimeterFrameView.SignalMode
import io.github.muserooms.ui.settings.MuseCards
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Says why a conversation did not open or broke off, and starts it again with one press. [onShown]: the card came up. */
internal class CallFailureCard(
    private val activity: Activity, private val cards: MuseCards,
    private val state: StateFlow<MuseRoomsUiState>, private val talk: TalkControls, private val onShown: () -> Unit,
) {
    private var dialog: Dialog? = null

    /** Shows the card while there is a failure to tell of; it goes by itself after a while. */
    suspend fun follow() = try {
        state.map { it.callFailure }.distinctUntilChanged().collectLatest { failure ->
            takeAway()
            if (failure != null) {
                show(failure)
                delay(SHOWN_MS)
                talk.closeFailure()
            }
        }
    } finally {
        takeAway()
    }

    /** Not the owner's doing: the failure stays in the state, for the next screen. */
    private fun takeAway() {
        dialog?.setOnDismissListener(null)
        dialog?.dismiss()
        dialog = null
    }

    private fun show(failure: CallFailure) {
        val card = cards.card(680)
        card.text(activity.getString(if (failure.why == Why.BROKEN_OFF) R.string.call_broken_title else R.string.call_failed_title), 26, bold = true)
        card.text(when (failure.why) {
            Why.CHAT_GONE -> activity.getString(R.string.call_failed_chat_gone, failure.chat)
            Why.SERVER -> activity.getString(R.string.call_failed_server, failure.status)
            Why.UNREACHABLE -> activity.getString(R.string.call_failed_unreachable)
            Why.BROKEN_OFF -> activity.getString(R.string.call_broken_lead)
        }, 20, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(activity.getString(R.string.cd_close), false) { card.dialog.dismiss() },
            card.button(activity.getString(if (failure.why == Why.CHAT_GONE) R.string.call_failed_talk_main else R.string.call_failed_again), true) {
                card.dialog.dismiss()
                talk.start()
            })
        card.dialog.setOnDismissListener { talk.closeFailure() }
        // The yellow light at the screen's edge ([SignalMode.FAILED]) darkens the room itself, to stay bright.
        dialog = card.show(cancelable = true, dim = 0f)
        onShown()
    }

    private companion object { const val SHOWN_MS = 30_000L }
}
