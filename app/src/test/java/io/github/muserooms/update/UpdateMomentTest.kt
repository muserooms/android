package io.github.muserooms.update

import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateMomentTest {
    private val idle = MuseRoomsUiState()
    private val hanako = PhoneCaller("Hanako")
    private fun waits(st: MuseRoomsUiState = idle, conversation: Boolean = false, callSoundHere: Boolean = false, voiceRecording: Boolean = false) =
        UpdateMoment.mustWait(st, conversation, callSoundHere, voiceRecording)

    @Test fun anIdleDeviceUpdatesEvenWhileItRests() {
        assertFalse(waits())
        assertFalse(waits(idle.copy(resting = true)))
    }

    @Test fun aPhoneCallIsNotCutOff() {
        assertTrue(waits(idle.copy(phoneCalls = PhoneCalls(ringing = hanako))))
        assertTrue(waits(idle.copy(phoneCalls = PhoneCalls(dialing = true))))
        assertTrue(waits(idle.copy(phoneCalls = PhoneCalls(talking = true))))
        assertTrue(waits(idle.copy(callFace = CallFace.Talking(hanako, since = 0, muted = false))))
        // The phone's notice of the call can be lost while its sound still runs here.
        assertTrue(waits(callSoundHere = true))
    }

    @Test fun aConversationIsNotCutOffFromItsStartToItsEnd() {
        assertTrue(waits(conversation = true))
        CallPhase.values().filter { it != CallPhase.IDLE }.forEach { assertTrue(it.name, waits(idle.copy(callPhase = it))) }
    }

    @Test fun musesOwnCallAndWordsAreNotCutOff() {
        assertTrue(waits(idle.copy(museCalling = true)))
        assertTrue(waits(idle.copy(museConnecting = true)))
        assertTrue(waits(idle.copy(museSpeaking = true)))
    }

    @Test fun aVoiceBeingRecordedIsNotCutOff() = assertTrue(waits(voiceRecording = true))
}
