package io.github.muserooms.phone

import android.util.Log
import io.github.muserooms.base.EndReason
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCalls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The owner's phone calls, as the room goes along with them: Muse and the music give way to a call, the owner can talk to
 * Muse in the middle of one, and Muse can place one for them.
 */
internal class OwnerCalls(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    /** Phone calls on the Echo Show itself, or null where it cannot carry their sound. */
    private val line: () -> Line?,
    private val room: Room,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /** The Echo Show as the phone's hands-free. */
    interface Line {
        /** The phone can be called through. */
        val connected: Boolean
        /** The owner talks through the Echo Show now. */
        val talking: Boolean
        /** The call waits while the owner talks to Muse. */
        var held: Boolean
        fun dial(digits: String)
        fun hangUp()
    }

    /** The rest of the app, as a call changes it. */
    interface Room {
        /** A conversation with Muse is on. */
        val inTalk: Boolean
        /** Starts one inside the phone call; false when that is not possible now. */
        fun startTalk(): Boolean
        /** The owner does not say their wake word for the training any more. */
        fun stopRecordingVoice()
        fun hangUp(reason: EndReason, expectedCall: Long? = null)
        /** Stops Muse's recorded voice. */
        fun stopVoice()
        /** The phone rings, or does not any more. */
        fun ringing(on: Boolean)
        /** The owner is busy with the phone, or free again: the music follows. */
        fun quiet(busy: Boolean)
    }

    /** The owner says "Hey Muse" in a phone call: the call is held while they talk. */
    private val aside = CallAside(scope,
        hold = { on ->
            line()?.held = on
            _state.update { it.copy(phoneHeld = on) }
        },
        startTalk = { room.startTalk() },
        talking = { room.inTalk || _state.value.callPhase != CallPhase.IDLE },
        onPhone = { ownerOnPhone },
    )

    /** The owner's phone rings or is in a call: what is said there comes first. */
    val ownerOnPhone: Boolean get() = _state.value.phoneCalls.busy || line()?.talking == true

    /** By the wake word, or the button on the call card. */
    fun talkInCall() {
        scope.launch { if (line()?.talking == true) aside.begin() }
    }

    /** The first words after "Hey Muse" in a phone call ask to end that call: done here, without waiting for Muse. */
    fun endsCall(said: String, callGen: Long): Boolean {
        if (!aside.on || !PhoneWords.endCall(said)) return false
        line()?.hangUp()
        scope.launch { room.hangUp(EndReason.PHONE_HANG_UP, expectedCall = callGen) }
        return true
    }

    /** Why no phone call can be made from here now, for Muse; null when it can. */
    fun outProblem(): String? = when {
        line() == null -> "This Echo Show is not set up for phone calls."
        line()?.connected != true -> "The iPhone is not connected for calls. It has to be near, with Bluetooth on."
        _state.value.phoneCalls.busy -> "The owner is on the phone already."
        else -> null
    }

    /** Ends the conversation with Muse and calls [digits] through the owner's phone. */
    fun place(digits: String) {
        scope.launch {
            // Muse gets the command's answer first.
            pause(CALL_OUT_DELAY_MS)
            // It may have rung since the owner's yes.
            if (outProblem() != null) return@launch
            if (room.inTalk) room.hangUp(EndReason.PHONE_CALLING)
            line()?.dial(digits)
        }
    }

    /** The phone's calls changed, whichever way they were noticed. */
    fun follow(calls: PhoneCalls) {
        if (calls == _state.value.phoneCalls) return
        _state.update { it.copy(phoneCalls = calls) }
        room.ringing(calls.ringing != null)
        if (calls.busy) room.stopRecordingVoice()
        room.quiet(calls.busy)
        // The phone call is the owner's: Muse stops, and the room's microphone stops sending. Not when the
        // call is held for this conversation, unless another one rings.
        if (calls.busy && !(aside.on && calls.ringing == null)) {
            if (room.inTalk) {
                Log.i(TAG, "phone call; ending the conversation")
                room.hangUp(EndReason.PHONE_RINGING)
            }
            // Nor does a voice Muse sent talk over the call.
            room.stopVoice()
        }
    }

    private companion object {
        const val TAG = "MuseRooms"
        const val CALL_OUT_DELAY_MS = 300L
    }
}
