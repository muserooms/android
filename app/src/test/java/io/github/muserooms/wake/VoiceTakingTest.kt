package io.github.muserooms.wake

import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.audio.RecordedVoice
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.room.ScreenRest
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.PhoneCalls
import io.github.muserooms.ui.homeState
import io.github.muserooms.voice.VoiceEnrollment.Line
import io.github.muserooms.voice.VoiceEnrollment.Place
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Someone is asked to say the wake word only while nothing else needs the microphone or the screen. */
@RunWith(RobolectricTestRunner::class)
class VoiceTakingTest {
    private val state = MutableStateFlow(homeState.copy(hasMicPermission = true, resting = true))
    private var inCall = false
    private val voice = object : RecordedVoice {
        override var playing = false
        override suspend fun play(mp3: ByteArray, limitMs: Int, onEnd: () -> Unit) = 0
        override fun stop() = Unit
    }
    private val enrollment = VoiceRecorder({ null }, EarconPlayer { 1f }).enrollment
    private val taking = VoiceTaking(state, { inCall }, ScreenRest(state, WakeCallGuard()), enrollment, voice)
    private val lines = listOf(Line("owner", "ねえテスト", Place.NEAR))

    @Test
    fun `it begins on the home screen, which wakes`() {
        assertTrue(taking.begin(lines))
        assertFalse(state.value.resting)
        assertEquals("ねえテスト", enrollment.session.value!!.let { it.lines[it.done].phrase })
    }

    @Test
    fun `a name that would not do for a folder is refused`() {
        for (name in listOf("", "../owner", "Owner", "a".repeat(21))) assertFalse(name, taking.begin(name, listOf("ねえテスト"), 3))
        assertTrue("the screen rests on", state.value.resting)
        assertTrue(taking.begin("guest1", listOf("ねえテスト"), 3))
    }

    @Test
    fun `not while anything else has the microphone or the screen`() {
        val home = state.value
        for (st in listOf(home.copy(callPhase = CallPhase.LISTENING), home.copy(museCalling = true), home.copy(hasMicPermission = false),
            home.copy(phoneCalls = PhoneCalls(talking = true)), home.copy(setupOverrideStep = 1), home.copy(isPaired = false))) {
            state.value = st
            assertFalse("$st", taking.begin(lines) || taking.begin("owner", listOf("ねえテスト"), 3))
        }
        state.value = home
        voice.playing = true
        assertFalse("Muse talks", taking.begin(lines))
        voice.playing = false
        inCall = true
        assertFalse(taking.begin(lines))
        assertTrue("the screen rests on", state.value.resting)
    }
}
