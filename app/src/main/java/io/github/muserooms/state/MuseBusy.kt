package io.github.muserooms.state

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** When Muse last used one of this device's commands, so the screen can show it is at work. */
object MuseBusy {
    /** How long one command keeps the mark busy; a run of commands keeps it going. */
    const val HOLD_MS = 4_000L

    private val _at = MutableStateFlow(0L)
    val at: StateFlow<Long> = _at

    fun mark() { _at.value = SystemClock.elapsedRealtime() }

    fun active(now: Long = SystemClock.elapsedRealtime()): Boolean =
        _at.value != 0L && now - _at.value < HOLD_MS
}
