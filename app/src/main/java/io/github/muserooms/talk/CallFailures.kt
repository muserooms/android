package io.github.muserooms.talk

import io.github.muserooms.link.EndCallSender
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Puts a [CallFailure] on the screen, after a look whether the chat was deleted in Muse. */
internal class CallFailures(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val inCall: () -> Boolean,
    private val ends: EndCallSender,
    /** Takes the deleted side chats off the list. */
    private val dropGoneChats: suspend () -> Unit,
) {
    /** The conversation of [request] is over because of [failure]. Muse's own call and a held phone call have their own cards. */
    fun failed(request: CallRequest, failure: CallFailure) {
        val st = _state.value
        // Nobody could close a card that does not show, and with the warning left a tap would start nothing.
        if (request.opening == Opening.MuseFirst || request.opening == Opening.Answer || st.museCalling || st.phoneHeld) return _state.update(::withoutWarning)
        val chat = request.chats?.selected?.takeIf { request.threadId == null && request.destination != null }
        scope.launch {
            var shown = failure
            if (chat != null && failure.why != CallFailure.Why.BROKEN_OFF) {
                // Muse answers a call to a deleted chat with an error like any other, so ask.
                withTimeoutOrNull(LOOK_MS) { dropGoneChats() }
                val gone = _state.value.chats?.let { it.threads[chat] != request.destination } == true
                if (gone) shown = CallFailure(CallFailure.Why.CHAT_GONE, chat = chat)
            }
            // The owner may have started another one meanwhile.
            _state.update { if (inCall() || it.callPhase != CallPhase.IDLE || it.pairedOwnerKey != request.ownerKey) it else it.copy(callFailure = shown) }
        }
    }

    /** The conversation was given up because Muse did not answer before the owner's words filled the buffer. */
    fun neverOpened() = _state.update { if (it.museCalling || it.phoneHeld) it else it.copy(callFailure = CallFailure(CallFailure.Why.UNREACHABLE)) }

    /** The owner has read it. */
    fun close() = _state.update { withoutWarning(it.copy(callFailure = null)) }

    /** With the link up, the warning of a conversation that failed is over too; else the link takes it away when it is back. */
    private fun withoutWarning(s: MuseRoomsUiState) =
        if (s.linkConnected && s.errorSeverity == ErrorSeverity.NETWORK_WARNING) ends.withoutError(s) else s

    private companion object { const val LOOK_MS = 5_000L }
}
