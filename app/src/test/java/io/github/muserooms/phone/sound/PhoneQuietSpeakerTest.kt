package io.github.muserooms.phone.sound

import android.media.FakeAudioManager
import io.github.muserooms.FakeContext
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.PhoneQuiet
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.music.FakeSteps
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** No music while the owner is on the phone, and the music they had afterwards. */
class PhoneQuietSpeakerTest {
    private val app = FakeContext(File("unused"))
    private val audio = FakeAudioManager()
    private val music = FakePlayer()
    private val steps = FakeSteps()
    private fun quiet() = PhoneQuiet(PhoneQuietSpeaker(app, app.prefs("call"), audio, music)) { ms, step -> steps.after(ms) { step() } }

    @After fun free() { CallVolume.mutedForPhone = false }

    @Test fun theMusicStopsForTheCallAndPlaysOnAfterIt() {
        val quiet = quiet()
        quiet.follow(true)
        assertTrue(audio.musicMuted && CallVolume.mutedForPhone)
        assertEquals(listOf("pause for the phone"), music.done)
        quiet.follow(false)
        steps.pass(1_000)
        assertTrue("an answered call is a new notice a moment later", audio.musicMuted)
        steps.pass(1_000)
        assertFalse(audio.musicMuted || CallVolume.mutedForPhone)
        assertEquals(listOf("pause for the phone", "resume"), music.done)
    }

    @Test fun whatTheOwnerDidWithTheMusicMeanwhileStays() {
        val quiet = quiet()
        quiet.follow(true)
        music.orders++
        quiet.follow(false)
        steps.pass(2_000)
        assertFalse(audio.musicMuted)
        assertFalse("resume" in music.done)
    }

    @Test fun musicThatWasNotPlayingDoesNotStart() {
        music.state.value = music.state.value.copy(playback = "paused")
        val quiet = quiet()
        quiet.follow(true)
        quiet.follow(false)
        steps.pass(2_000)
        assertFalse("resume" in music.done)
    }

    @Test fun aRestartInTheCallDoesNotLeaveTheMusicMuted() {
        quiet().follow(true)
        quiet().recover()
        assertFalse(audio.musicMuted)
        assertEquals(false, app.prefs("call").kept["ring_muted"])
    }
}
