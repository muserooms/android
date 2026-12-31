package io.github.muserooms.ui.status

import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.ERROR_FRAME_MS
import io.github.muserooms.ui.common.PerimeterFrameView.SignalMode
import io.github.muserooms.ui.common.errorFrameShows

/** What the light at the screen's edge tells. [lookAgain] asks for another look at the state in so many ms. */
internal class EdgeLight(private val lookAgain: (Long) -> Unit) {
    /** The error the red frame last flashed for, and when it started. */
    private var error: String? = null
    private var errorSince = 0L

    /** The light for the state [st] at [now] (elapsedRealtime). */
    fun follow(st: MuseRoomsUiState, now: Long): SignalMode = when {
        // Until the microphone listens again.
        st.museCalling && st.museUnclear && st.callPhase != CallPhase.LISTENING -> SignalMode.UNCLEAR
        st.callPhase == CallPhase.CONNECTING || st.callPhase == CallPhase.WAKING_VM -> SignalMode.CONNECTING
        st.callPhase == CallPhase.LISTENING -> SignalMode.LISTENING
        st.callPhase == CallPhase.THINKING -> SignalMode.THINKING
        st.callPhase == CallPhase.SPEAKING -> SignalMode.SPEAKING
        // Yellow with the card that says why; the error behind it is told then, and does not flash red once the card goes.
        st.callFailure != null -> { errorNew(st, now); SignalMode.FAILED }
        // Errors are red; amber is kept for the hang-up countdown and yellow for an unclear answer, so they never read alike.
        // Only for a short time when the error appears; the message stays on screen.
        errorNew(st, now) -> SignalMode.ERROR
        else -> SignalMode.OFF
    }

    /** True while a new error is in its first [ERROR_FRAME_MS]; it asks for a look after that, to turn the frame off. */
    private fun errorNew(st: MuseRoomsUiState, now: Long): Boolean {
        val key = if (st.errorSeverity == ErrorSeverity.NONE) null else "${st.errorSeverity}|${st.errorMessage}"
        if (key != error) {
            error = key
            errorSince = now
            if (key != null) lookAgain(ERROR_FRAME_MS + 50)
        }
        return errorFrameShows(key != null, errorSince, now)
    }
}
