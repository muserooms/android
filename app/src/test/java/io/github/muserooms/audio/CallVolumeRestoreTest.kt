package io.github.muserooms.audio

import android.content.Context
import android.media.AudioManager
import android.media.FakeAudioManager
import io.github.muserooms.FakeContext
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** The music's volume around a conversation: it always comes back, to the level the owner wants. */
class CallVolumeRestoreTest {
    companion object {
        /** One of each for all: the app keeps the first it saw. */
        private val audio = FakeAudioManager()
        private val app = FakeContext(File("unused"))
        private val android = CallVolume.audioOf

        @BeforeClass @JvmStatic fun useOurs() { CallVolume.audioOf = { audio } }
        @AfterClass @JvmStatic fun putBack() { CallVolume.audioOf = android }
    }

    private val kept = app.prefs("call_volume").kept
    private var music
        get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        set(level) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
    private val voice get() = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)

    @Before fun music10() { kept.clear(); music = 10 }

    @After fun callOver() {
        CallVolume.mutedForPhone = false
        CallVolume.restore(app)
        assertFalse(CallVolume.ducked)
    }

    @Test fun theMusicComesBackAfterTheCall() {
        CallVolume.duck(app)
        assertEquals(4, music)
        assertEquals(10, CallVolume.musicIndex(audio))
        CallVolume.restore(app)
        assertEquals(10, music)
        assertTrue(kept.isEmpty())
        // Only once: what the owner sets then stays.
        music = 7
        CallVolume.restore(app)
        assertEquals(7, music)
    }

    @Test fun aVolumeSetInTheCallIsForAfterIt() {
        CallVolume.duck(app)
        CallVolume.setMusicIndex(app, 6)
        assertEquals(4, music)
        assertTrue(CallVolume.step(app, up = true))
        assertEquals(4, music)
        CallVolume.restore(app)
        assertEquals(7, music)
    }

    @Test fun anAppStoppedInACallBringsTheMusicBackAtItsNextStart() {
        CallVolume.duck(app)
        val left = HashMap(kept)
        CallVolume.restore(app)
        kept += left; music = 4
        CallVolume.recover(app)
        assertEquals(10, music)
        // Not at every start.
        music = 4
        CallVolume.recover(app)
        assertEquals(4, music)
    }

    @Test fun aLevelSetSinceTheAppStoppedIsKept() {
        CallVolume.duck(app)
        val left = HashMap(kept)
        CallVolume.restore(app)
        kept += left; music = 8
        CallVolume.recover(app)
        assertEquals(8, music)
    }

    @Test fun mutedMusicIsNotTakenForAVolumeOfZero() {
        CallVolume.duck(app)
        val left = HashMap(kept)
        CallVolume.restore(app)
        kept += left; music = 4; audio.musicMuted = true
        CallVolume.recover(app)
        assertEquals(10, music)
    }

    @Test fun aConversationThatAPhoneCallEndsLeavesTheMusicForLater() {
        CallVolume.duck(app)
        audio.musicMuted = true; CallVolume.mutedForPhone = true
        CallVolume.restore(app)
        assertTrue(audio.musicMuted)
        assertEquals(10, CallVolume.musicIndex(audio))
        audio.musicMuted = false; CallVolume.mutedForPhone = false
        CallVolume.unmuted(app)
        assertEquals(10, music)
    }

    @Test fun aFadeCutOffByARestartDoesNotLeaveSilence() {
        kept["faded_from"] = 9; music = 0
        CallVolume.recover(app)
        assertEquals(9, music)
        assertTrue(kept.isEmpty())
    }

    @Test fun aStepIsLeftForTheVoiceAboveTheMusic() {
        CallVolume.setMusicIndex(app, 15)
        assertEquals(14, music)
        assertTrue("nothing to do at the top", CallVolume.step(app, up = true))
        assertFalse("the key is Android's", CallVolume.step(app, up = false))
        // Set higher in Android's own settings.
        music = 15
        CallVolume.syncVoice(app)
        assertEquals(14, music)
    }

    @Test fun theVoiceGoesDownAtOnceButNotUpWhileItSounds() {
        CallVolume.setMusicIndex(app, 2)
        assertEquals(1, voice)
        CallVolume.setMusicIndex(app, 14)
        assertEquals("the louder step waits", 1, voice)
    }

    @Test fun roomForTheVoiceIsMadeOnce() {
        CallVolume.makeRoom(app)
        assertEquals(9, music)
        CallVolume.makeRoom(app)
        assertEquals(9, music)
    }

    @Test fun musicAsLowAsItGoesIsNotTurnedDown() {
        music = 1
        CallVolume.duck(app)
        assertFalse(CallVolume.ducked)
        assertEquals(1, music)
    }

    @Test fun aSecondConversationKeepsTheLevelFromBeforeTheFirst() {
        CallVolume.duck(app)
        CallVolume.duck(app)
        CallVolume.restore(app)
        assertEquals(10, music)
    }

    @Test fun theVolumeKeysMoveTheLevelForAfterTheCallAndStopAtTheEnds() {
        CallVolume.duck(app)
        assertTrue(CallVolume.step(app, up = false))
        assertEquals(9, CallVolume.musicIndex(audio))
        repeat(20) { CallVolume.step(app, up = true) }
        assertEquals(14, CallVolume.musicIndex(audio))
        repeat(20) { CallVolume.step(app, up = false) }
        assertEquals(0, CallVolume.musicIndex(audio))
        CallVolume.restore(app)
        assertEquals("the owner turned it off", 0, music)
    }

    /** The caller has a level of their own, which the music's does not move. */
    @Test fun inAPhoneCallTheVoiceFollowsTheCallersLevel() {
        CallVolume.setMusicIndex(app, 14)
        try {
            CallVolume.callLevel = 2
            CallVolume.syncVoice(app)
            assertEquals(1, voice)
            assertEquals(14, music)
        } finally { CallVolume.callLevel = null }
    }

    /** As on a model whose call volume is the owner's: neither music, a conversation nor a phone call changes it for good. */
    @Test fun aCallVolumeSetByHandStaysWhereTheModelKeepsIt() {
        val asked = CallVolume.keepsCallVolume
        CallVolume.keepsCallVolume = { true }
        try {
            for (manual in listOf(1, 4)) {
                audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, manual, 0)
                CallVolume.syncVoice(app)
                CallVolume.setMusicIndex(app, 14)
                CallVolume.duck(app)
                assertEquals(manual, voice)
                CallVolume.restore(app)
                assertEquals(manual, voice)
            }
            CallVolume.callLevel = 2
            CallVolume.syncVoice(app)
            assertEquals("the caller has a level of their own", 1, voice)
            CallVolume.callLevel = null
            CallVolume.syncVoice(app)
            assertEquals("back after the phone call", 4, voice)
        } finally {
            CallVolume.callLevel = null
            CallVolume.keepsCallVolume = asked
        }
    }

    @Test fun withoutAnAudioServiceNothingBreaks() {
        CallVolume.audioOf = { null }
        try {
            var stopped = 0
            CallVolume.fadeOut(app, { true }) { stopped++ }
            assertEquals("the player still stops", 1, stopped)
            CallVolume.duck(app); CallVolume.syncVoice(app); CallVolume.setMusicIndex(app, 5)
            assertFalse(CallVolume.ducked || CallVolume.step(app, up = true))
        } finally { CallVolume.audioOf = { audio } }
        assertEquals(10, music)
    }
}
