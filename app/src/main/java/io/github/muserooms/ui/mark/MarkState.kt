package io.github.muserooms.ui.mark

import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState

/** What Muse's mark tells. */
internal enum class MarkState {
    ONLINE, LISTENING, WORKING, MUTED,
    /** The red light is off on purpose too. */
    MUTED_QUIET,
    RESTING, SUSPENDED,
    /** Trying to reach Muse: the network is up. */
    CONNECTING,
    /** Nothing to try until Wi-Fi is back. */
    OFFLINE;

    companion object {
        /** [commands]: Muse uses this device's commands. [shown]: the mark is on the screen, so it may move. */
        fun of(st: MuseRoomsUiState, commands: Boolean, shown: Boolean): MarkState {
            val busy = st.callPhase == CallPhase.THINKING || st.callPhase == CallPhase.CONNECTING ||
                st.callPhase == CallPhase.WAKING_VM || commands
            return when {
                st.suspendedVmId != null || (st.linkResting && !st.linkConnected) -> SUSPENDED
                // Grey: moving while it is still trying (the network is up), still when Wi-Fi is away.
                !st.linkConnected -> if (st.linkConnecting) CONNECTING else OFFLINE
                // Resting comes first: a short press after the long press (mic off) puts Muse to sleep.
                st.resting -> RESTING
                st.hardwareMicMuted && st.micMuteQuiet -> MUTED_QUIET
                st.hardwareMicMuted -> MUTED
                busy && shown -> WORKING
                st.callPhase == CallPhase.LISTENING && shown -> LISTENING
                else -> ONLINE
            }
        }
    }
}

/** How far the mark is filled while listening, 0 to 1, from the loudness of the room. */
internal class MarkLevel {
    var value = 0f
        private set

    fun reset() { value = 0f }

    fun follow(micRms: Int): Float {
        val norm = (micRms / 1800f).coerceIn(0f, 1f)
        // Rise fast, fall slowly, so speech reads as one movement rather than flicker.
        value = if (norm > value) value * 0.4f + norm * 0.6f else value * 0.82f + norm * 0.18f
        return value
    }
}
