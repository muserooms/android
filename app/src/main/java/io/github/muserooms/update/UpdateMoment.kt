package io.github.muserooms.update

import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState

/**
 * Whether an update has to wait: installing one restarts the app, which would cut off a phone call through the Echo
 * Show, a conversation with Muse, Muse's own call or words, or a voice being recorded. Pure.
 */
internal object UpdateMoment {
    /** [conversation]: one with Muse is open. [callSoundHere]: a phone call's sound runs here. [voiceRecording]: the owner records samples. */
    fun mustWait(st: MuseRoomsUiState, conversation: Boolean, callSoundHere: Boolean, voiceRecording: Boolean): Boolean =
        conversation || st.callPhase != CallPhase.IDLE ||
            st.phoneCalls.busy || st.callFace != null || callSoundHere ||
            st.museCalling || st.museConnecting || st.museSpeaking || voiceRecording
}
