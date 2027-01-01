package io.github.muserooms.wake

import io.github.muserooms.audio.RecordedVoice
import io.github.muserooms.room.ScreenRest
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.voice.VoiceEnrollment
import kotlinx.coroutines.flow.StateFlow

/** Opens the card that records someone saying the wake word; not while anything else has the microphone or the screen. */
internal class VoiceTaking(
    private val state: StateFlow<MuseRoomsUiState>,
    private val inCall: () -> Boolean,
    private val rest: ScreenRest,
    private val enrollment: VoiceEnrollment,
    private val museVoice: RecordedVoice,
) {
    /** Nothing else wants the microphone or the screen. */
    val possible: Boolean
        get() = state.value.let { s ->
            !inCall() && state.value.callPhase == CallPhase.IDLE && !s.museCalling && !museVoice.playing && !s.phoneCalls.busy &&
                s.hasMicPermission && s.effectiveStage == ScreenStage.STANDBY
        }

    fun begin(person: String, phrases: List<String>, count: Int): Boolean {
        if (!possible || !Regex("[a-z0-9]{1,20}").matches(person)) return false
        rest.end()
        return enrollment.begin(person, phrases, count)
    }

    fun begin(lines: List<VoiceEnrollment.Line>): Boolean {
        if (!possible) return false
        rest.end()
        return enrollment.begin(lines)
    }
}
