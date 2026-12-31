package io.github.muserooms.room

import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The screen at rest: dark, and with the wake word off unless it listens on. */
internal class ScreenRest(
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val wakeCalls: WakeCallGuard,
) {
    fun set(on: Boolean, listens: Boolean = false) {
        val cur = _state.value
        if (cur.resting == on && (!on || cur.restListens == listens)) return
        _state.update { it.copy(resting = on, restListens = on && listens) }
        wakeCalls.reset()
    }

    /** Something needs the screen. */
    fun end() {
        if (_state.value.resting) set(false)
    }

    /** A call that starts while Muse rests (wake word, or Muse calling) wakes it. */
    fun follow(s: MuseRoomsUiState) {
        if (s.resting && s.callPhase != CallPhase.IDLE) set(false)
    }
}
