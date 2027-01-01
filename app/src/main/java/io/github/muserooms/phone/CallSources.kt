package io.github.muserooms.phone

import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.phone.calls.AnsweredRing
import io.github.muserooms.phone.calls.CallFaces
import io.github.muserooms.phone.calls.CallJournal
import io.github.muserooms.phone.calls.CallRecord
import io.github.muserooms.phone.calls.HandsFreeState
import io.github.muserooms.phone.calls.with
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCalls
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The phone's calls come from two sources: the iPhone's notifications and the hands-free connection. This joins them for
 * the card on the screen, the history and the rest of the app ([follow]). Call it from one thread.
 */
internal class CallSources(
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    elapsedMs: () -> Long,
    epochMs: () -> Long,
    /** Runs a step after a delay. */
    later: (Long, () -> Unit) -> Unit,
    /** The call that goes on is being recorded. */
    private val recording: () -> Boolean,
    keep: (CallRecord) -> Unit,
    /** A call is on the screen. */
    private val onShown: () -> Unit,
    private val follow: (PhoneCalls) -> Unit,
) {
    private val faces = CallFaces(elapsedMs, later) { face ->
        _state.update { it.copy(callFace = face) }
        if (face != null) onShown()
    }
    private val journal = CallJournal(epochMs, later, keep)
    private val answered = AnsweredRing()
    private var noticed = PhoneCalls()
    private var line = HandsFreeState()
    private var muted = false

    fun noticed(calls: PhoneCalls) {
        noticed = calls
        both()
    }

    fun line(now: HandsFreeState, muted: Boolean) {
        line = now
        this.muted = muted
        _state.update { it.copy(callRecording = recording()) }
        both()
    }

    private fun both() {
        val calls = answered.without(noticed, line)
        faces.follow(calls, line, muted)
        journal.follow(calls, line)
        follow(calls.with(line))
    }

    /** The phone's notification of a call, for the history. */
    fun seen(n: PhoneNotice) = journal.seen(n)
}
