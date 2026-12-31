package io.github.muserooms.talk

import android.app.Application
import android.media.AudioManager
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.music.MusicState
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The music goes down for a conversation and comes back after it. */
@RunWith(RobolectricTestRunner::class)
class MusicUnderTalkTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val state = MutableStateFlow(MuseRoomsUiState())
    private val music = MutableStateFlow(MusicState())
    private val under = MusicUnderTalk(state, music)
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Before
    fun loud() {
        // One for the whole app: another test may have left its music fading out or muted.
        CallVolume.finishFade()
        CallVolume.mutedForPhone = false
        app.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_MUSIC, 10, 0)
    }

    @After
    fun done() { scope.cancel(); CallVolume.restore(app) }

    private fun talk(phase: CallPhase) { state.value = MuseRoomsUiState(callPhase = phase); under.follow(app, state.value) }
    private fun plays(on: Boolean) { music.value = MusicState(session = true, phoneConnected = true, playback = if (on) "playing" else "paused") }

    @Test
    fun `what plays goes down for the whole conversation`() {
        plays(true)
        talk(CallPhase.CONNECTING)
        assertTrue(CallVolume.ducked)
        talk(CallPhase.LISTENING)
        assertTrue(CallVolume.ducked)
        talk(CallPhase.IDLE)
        assertFalse(CallVolume.ducked)
    }

    @Test
    fun `with nothing playing the volume stays`() {
        plays(false)
        talk(CallPhase.LISTENING)
        assertFalse(CallVolume.ducked)
    }

    @Test
    fun `music that starts in the conversation goes down too, and outside one it does not`() {
        scope.launch { under.followMusic(app) }
        plays(true)
        assertFalse(CallVolume.ducked)
        plays(false)
        talk(CallPhase.LISTENING)
        assertFalse(CallVolume.ducked)
        plays(true)
        assertTrue(CallVolume.ducked)
        talk(CallPhase.IDLE)
        assertFalse(CallVolume.ducked)
    }
}
