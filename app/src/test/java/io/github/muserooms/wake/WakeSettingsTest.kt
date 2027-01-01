package io.github.muserooms.wake

import io.github.muserooms.FakePrefs
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class WakeSettingsTest {
    private val prefs = FakePrefs()
    private val state = MutableStateFlow(MuseRoomsUiState())
    private var anew = 0
    private val wake = WakeSettings(state, { prefs }, WakeWords({ null })) { anew++ }

    @Test fun theSensitivityIsHeardAtOnceAndSurvivesARestart() {
        wake.setSensitivity(WakeSensitivity.HIGH)
        assertEquals(1, anew)
        wake.setSensitivity(WakeSensitivity.HIGH)
        assertEquals("no change, no gap in listening", 1, anew)
        val restarted = MutableStateFlow(MuseRoomsUiState())
        WakeSettings(restarted, { prefs }, WakeWords({ null })) {}.restore()
        assertEquals(WakeSensitivity.HIGH, restarted.value.wakeSensitivity)
    }
}
