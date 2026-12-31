package io.github.muserooms.ui.room

import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState

/** Which of the loops Muse made for its room is due; "idle" is the room itself. */
internal class SceneLoop {
    /** Muse has thought or spoken in the conversation in view. */
    private var turned = false
    private var now = ""

    /** A new scene drops its state loop: choose it again for the new one. */
    fun forget() { now = "" }

    /**
     * The loop for the state [st], or null when it plays already. [asleep]: Muse sleeps with a clip of its own.
     * [ringShown]: a call's card is up. [musicPlays]: the phone's music plays in the room.
     * [has]: whether Muse made a loop of this name.
     */
    fun follow(
        st: MuseRoomsUiState, conversation: Boolean, asleep: Boolean, ringShown: Boolean, musicPlays: Boolean, has: (String) -> Boolean,
    ): String? {
        val phase = phase(st, conversation, asleep)
        // Opening the call keeps the loop that is already playing: switching to a listening clip
        // that looks the same restarted Muse from its first frame. The state clips take over once
        // Muse first thinks or speaks.
        if (!conversation) turned = false
        else if (phase == "think" || phase == "speak") turned = true
        val calm = if (!turned && (phase == "connect" || phase == "listen")) "idle" else phase
        val due = when {
            calm != "idle" -> calm
            // While the owner's iPhone rings, Muse's own incoming-call loop if it made one.
            ringShown && st.callFace is CallFace.Ringing && has("incoming") -> "incoming"
            // While the phone's music plays on standby, Muse's own music loop if it made one.
            musicPlays && has("music") -> "music"
            else -> calm
        }
        if (due == now) return null
        now = due
        return due
    }

    private fun phase(st: MuseRoomsUiState, conversation: Boolean, asleep: Boolean): String {
        // Muse's voice from sound.speak, outside a call: Muse talks in its room, even from sleep.
        // Muse asking "今いい？" while its call rings talks in its room too.
        val asking = st.museCalling && st.callPhase == CallPhase.SPEAKING
        return when {
            !conversation && (st.museSpeaking || asking) -> "speak"
            asleep -> "sleep"
            !conversation -> "idle"
            else -> when (st.callPhase) {
                CallPhase.IDLE -> "idle"
                CallPhase.CONNECTING, CallPhase.WAKING_VM -> "connect"
                CallPhase.LISTENING -> "listen"
                CallPhase.THINKING -> "think"
                CallPhase.SPEAKING -> "speak"
            }
        }
    }
}
