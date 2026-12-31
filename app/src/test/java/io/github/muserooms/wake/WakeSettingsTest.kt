package io.github.muserooms.wake

import io.github.muserooms.FakePrefs
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.room.ScreenRest
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCalls
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeSettingsTest {
    private val prefs = FakePrefs()
    private val state = MutableStateFlow(MuseRoomsUiState())
    private var anew = 0
    private val wake = WakeSettings(state, { prefs }) { anew++ }

    @Test fun theSensitivityIsHeardAtOnceAndSurvivesARestart() {
        wake.setSensitivity(WakeSensitivity.HIGH)
        assertEquals(1, anew)
        wake.setSensitivity(WakeSensitivity.HIGH)
        assertEquals("no change, no gap in listening", 1, anew)
        val restarted = MutableStateFlow(MuseRoomsUiState())
        WakeSettings(restarted, { prefs }) {}.restore()
        assertEquals(WakeSensitivity.HIGH, restarted.value.wakeSensitivity)
    }

    /** The owner's voice is recorded only from the quiet standby screen. */
    @Test fun aVoiceIsRecordedOnlyWhenNothingElseHasTheMicrophone() {
        var inCall = false
        val taking = VoiceTaking(state, { inCall }, ScreenRest(state, WakeCallGuard()))
        val ready = MuseRoomsUiState(hasSdkToken = true, isPaired = true, hasMicPermission = true)
        state.value = ready
        assertTrue(taking.possible)
        for (busy in listOf(ready.copy(callPhase = CallPhase.LISTENING), ready.copy(museCalling = true), ready.copy(hasMicPermission = false),
            ready.copy(phoneCalls = PhoneCalls(talking = true)), ready.copy(setupOverrideStep = 1), ready.copy(isPaired = false))) {
            state.value = busy
            assertFalse("$busy", taking.possible)
        }
        state.value = ready.copy(resting = true)
        inCall = true
        assertFalse(taking.begin("owner", listOf("Hey"), 1))
        inCall = false
        assertFalse("a name for a folder", taking.begin("../owner", listOf("Hey"), 1))
        assertTrue("the screen rests on", state.value.resting)
    }
}
