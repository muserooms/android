package io.github.muserooms.ui.input

import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage

/** What Back does: it closes what is on top. */
internal enum class BackStep {
    CLOSE_PIN, CLOSE_SETTINGS,
    /** What has the whole screen goes. */
    CLOSE_FULL,
    /** A page back in the browser, or out of it. */
    PAGE_BACK,
    HANG_UP, LEAVE_SETUP,
    /** Nothing: the resident display never leaves the screen. */
    STAY,
    /** What Android does with it. */
    SYSTEM;

    companion object {
        fun of(st: MuseRoomsUiState, pin: Boolean, settings: Boolean, page: Boolean, full: Boolean = false): BackStep = when {
            pin -> CLOSE_PIN
            settings -> CLOSE_SETTINGS
            full -> CLOSE_FULL
            page -> PAGE_BACK
            st.effectiveStage == ScreenStage.CALL -> HANG_UP
            st.effectiveStage == ScreenStage.STANDBY -> STAY
            st.setupOverrideStep != null && st.hasSdkToken && st.isPaired -> LEAVE_SETUP
            else -> SYSTEM
        }
    }
}
