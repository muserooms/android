package io.github.muserooms.ui.standby

import io.github.muserooms.state.MuseRoomsUiState

/**
 * Any link outage (no Wi-Fi, or Wi-Fi up but Muse out of reach) that has lasted a while.
 * The link loop does not always raise a warning (an unreachable host only drops the link),
 * so the link itself decides; a sleeping VM and a needed re-pair have their own screens.
 *
 * [lookAgain] asks for another look at the state in so many ms, or no more (null). Times are elapsedRealtime.
 */
internal class LinkOutage(private val lookAgain: (Long?) -> Unit) {
    private var since = 0L

    /** On every screen: once the link is back, the next outage counts from its own start. */
    fun follow(st: MuseRoomsUiState) {
        if (since != 0L && st.linkConnected) end()
    }

    /** Whether Muse has been out of reach for so long that the home screen says so in words. */
    fun long(st: MuseRoomsUiState, now: Long): Boolean {
        if (!st.linkBlocksTalk) { end(); return false }
        if (since == 0L) {
            since = now
            lookAgain(WORDS_MS + 50L)
        }
        return now - since >= WORDS_MS
    }

    private fun end() {
        since = 0L
        lookAgain(null)
    }

    companion object {
        /** How long Wi-Fi must stay away before the home screen says so in words. */
        const val WORDS_MS = 120_000L
    }
}
