package io.github.muserooms.audio

import android.media.AudioManager
import android.media.FakeAudioManager
import io.github.muserooms.FakeContext
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The music's volume around a conversation: it always comes back, to the level the owner wants. */
class CallVolumeRestoreTest {
    private val audio = FakeAudioManager()
    private val app = FakeContext(File("unused"))
    private val volume = CallVolume({ app }, { audio })

    private val kept = app.prefs("call_volume").kept
    private var music
        get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        set(level) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
    private val voice get() = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)

    @Before fun music10() { kept.clear(); music = 10 }

    @Test fun theMusicComesBackAfterTheCall() {
        volume.duck()
        assertEquals(4, music)
        assertEquals(10, volume.musicIndex(audio))
        volume.restore()
        assertEquals(10, music)
        assertTrue(kept.isEmpty())
        // Only once: what the owner sets then stays.
        music = 7
        volume.restore()
        assertEquals(7, music)
    }

    @Test fun aVolumeSetInTheCallIsForAfterIt() {
        volume.duck()
        volume.setMusicIndex(6)
        assertEquals(4, music)
        assertTrue(volume.step(up = true))
        assertEquals(4, music)
        volume.restore()
        assertEquals(7, music)
    }

    @Test fun anAppStoppedInACallBringsTheMusicBackAtItsNextStart() {
        volume.duck()
        val left = HashMap(kept)
        volume.restore()
        kept += left; music = 4
        volume.recover()
        assertEquals(10, music)
        // Not at every start.
        music = 4
        volume.recover()
        assertEquals(4, music)
    }

    @Test fun aLevelSetSinceTheAppStoppedIsKept() {
        volume.duck()
        val left = HashMap(kept)
        volume.restore()
        kept += left; music = 8
        volume.recover()
        assertEquals(8, music)
    }

    @Test fun mutedMusicIsNotTakenForAVolumeOfZero() {
        volume.duck()
        val left = HashMap(kept)
        volume.restore()
        kept += left; music = 4; audio.musicMuted = true
        volume.recover()
        assertEquals(10, music)
    }

    @Test fun aConversationThatAPhoneCallEndsLeavesTheMusicForLater() {
        volume.duck()
        audio.musicMuted = true; volume.mutedForPhone = true
        volume.restore()
        assertTrue(audio.musicMuted)
        assertEquals(10, volume.musicIndex(audio))
        audio.musicMuted = false; volume.mutedForPhone = false
        volume.unmuted()
        assertEquals(10, music)
    }

    @Test fun aFadeCutOffByARestartDoesNotLeaveSilence() {
        kept["faded_from"] = 9; music = 0
        volume.recover()
        assertEquals(9, music)
        assertTrue(kept.isEmpty())
    }

    @Test fun aStepIsLeftForTheVoiceAboveTheMusic() {
        volume.setMusicIndex(15)
        assertEquals(14, music)
        assertTrue("nothing to do at the top", volume.step(up = true))
        assertFalse("the key is Android's", volume.step(up = false))
        // Set higher in Android's own settings.
        music = 15
        volume.syncVoice()
        assertEquals(14, music)
    }

    @Test fun theVoiceGoesDownAtOnceButNotUpWhileItSounds() {
        volume.setMusicIndex(2)
        assertEquals(1, voice)
        volume.setMusicIndex(14)
        assertEquals("the louder step waits", 1, voice)
    }

    @Test fun roomForTheVoiceIsMadeOnce() {
        volume.makeRoom()
        assertEquals(9, music)
        volume.makeRoom()
        assertEquals(9, music)
    }

    @Test fun musicAsLowAsItGoesIsNotTurnedDown() {
        music = 1
        volume.duck()
        assertFalse(volume.ducked)
        assertEquals(1, music)
    }

    @Test fun aSecondConversationKeepsTheLevelFromBeforeTheFirst() {
        volume.duck()
        volume.duck()
        volume.restore()
        assertEquals(10, music)
    }

    @Test fun theVolumeKeysMoveTheLevelForAfterTheCallAndStopAtTheEnds() {
        volume.duck()
        assertTrue(volume.step(up = false))
        assertEquals(9, volume.musicIndex(audio))
        repeat(20) { volume.step(up = true) }
        assertEquals(14, volume.musicIndex(audio))
        repeat(20) { volume.step(up = false) }
        assertEquals(0, volume.musicIndex(audio))
        volume.restore()
        assertEquals("the owner turned it off", 0, music)
    }

    /** The caller has a level of their own, which the music's does not move. */
    @Test fun inAPhoneCallTheVoiceFollowsTheCallersLevel() {
        volume.setMusicIndex(14)
        volume.callLevel = 2
        volume.syncVoice()
        assertEquals(1, voice)
        assertEquals(14, music)
    }

    /** As on a model whose call volume is the owner's: neither music, a conversation nor a phone call changes it for good. */
    @Test fun aCallVolumeSetByHandStaysWhereTheModelKeepsIt() {
        val volume = CallVolume({ app }, { audio }, { true })
        for (manual in listOf(1, 4)) {
            audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, manual, 0)
            volume.syncVoice()
            volume.setMusicIndex(14)
            volume.duck()
            assertEquals(manual, voice)
            volume.restore()
            assertEquals(manual, voice)
        }
        volume.callLevel = 2
        volume.syncVoice()
        assertEquals("the caller has a level of their own", 1, voice)
        volume.callLevel = null
        volume.syncVoice()
        assertEquals("back after the phone call", 4, voice)
    }

    @Test fun withoutAnAudioServiceNothingBreaks() {
        val volume = CallVolume({ app }, { null })
        var stopped = 0
        volume.fadeOut({ true }) { stopped++ }
        assertEquals("the player still stops", 1, stopped)
        volume.duck(); volume.syncVoice(); volume.setMusicIndex(5)
        assertFalse(volume.ducked || volume.step(up = true))
        assertEquals(10, music)
    }
}
