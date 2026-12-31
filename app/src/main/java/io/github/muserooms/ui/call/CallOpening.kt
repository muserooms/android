package io.github.muserooms.ui.call

import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage

/**
 * Whether the call screen is up. Right after the wake word the home screen stays as it
 * is, with only the edge glow listening; the call screen comes in once there is
 * something to show (Muse thinking or speaking, captions, video) or the owner taps.
 */
internal class CallOpening {
    /** A tap opens it at once. */
    var open = false
    private var openAt = 0L

    /**
     * Follows the state at [now] (uptime). [asking]: the call card asks whether to call someone.
     * True when it has just begun to wait: look again after [WAIT_MS].
     */
    fun follow(st: MuseRoomsUiState, asking: Boolean, now: Long): Boolean {
        when {
            st.callPhase == CallPhase.IDLE || st.effectiveStage != ScreenStage.CALL -> close()
            // Muse calling and nobody has answered: the ring card, not the conversation.
            st.museCalling -> close()
            // A word with Muse in a phone call: the call's card stays, with the way back to it.
            st.phoneHeld -> close()
            // Whether to call someone: the call card takes the conversation's place until the owner answers.
            asking -> close()
            // The answer to Muse's call: the conversation opens on the right at once, and closes when it ends.
            st.museCallTalk -> open = true
            st.videoCallEnabled -> open = true
            // A short request Muse may run as a quick action: the card waits; the call may just close.
            st.quickPending -> openAt = 0L
            !open && (st.callPhase == CallPhase.THINKING || st.callPhase == CallPhase.SPEAKING ||
                st.transcriptText.isNotBlank()) -> {
                // A short wait first: "Hey Muse ... never mind" ends the call within it, so the card
                // does not open just to close.
                if (openAt == 0L) {
                    openAt = now + WAIT_MS
                    return true
                }
                if (now >= openAt) open = true
            }
        }
        return false
    }

    private fun close() {
        open = false
        openAt = 0L
    }

    companion object {
        /** How long a call waits before opening the card, for an end word to close it first. */
        const val WAIT_MS = 800L
    }
}
