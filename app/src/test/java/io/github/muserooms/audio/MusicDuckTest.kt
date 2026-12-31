package io.github.muserooms.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicDuckTest {
    /** Like Android's music stream: muted, it reads as 0, and setting a level ends the mute. */
    private class Stream(var index: Int) : MusicDuck.Music {
        override var muted = false
        var kept: Pair<Int, Int>? = null
        override var level: Int
            get() = if (muted) 0 else index
            set(v) { index = v; muted = false }
        override fun remember(level: Int?, to: Int) { kept = level?.let { it to to } }
    }

    private val music = Stream(10)
    private val duck = MusicDuck(music)

    @Test fun theMusicComesBackAfterAConversation() {
        duck.down(10, 3)
        assertEquals(3, music.level)
        assertEquals(10 to 3, music.kept)
        assertTrue(duck.back())
        assertEquals(10, music.level)
        assertNull(music.kept)
    }

    @Test fun aPhoneCallThatEndsTheConversationDoesNotLeaveTheMusicQuiet() {
        duck.down(10, 3)
        music.muted = true
        assertFalse(duck.back())
        assertTrue("the ringtone stays muted", music.muted)
        assertEquals("a restart in the call still brings it back", 10 to 3, music.kept)
        music.muted = false
        assertTrue(duck.unmuted())
        assertEquals(10, music.level)
        assertNull(duck.saved)
    }

    @Test fun aConversationStillOnKeepsTheMusicDownAfterThePhone() {
        duck.down(10, 3)
        music.muted = true
        music.muted = false
        assertFalse(duck.unmuted())
        assertEquals(3, music.level)
        assertTrue(duck.back())
        assertEquals(10, music.level)
    }

    @Test fun aLevelSetByTheOwnerCounts() {
        duck.down(10, 3)
        assertTrue(duck.change(7))
        duck.back()
        assertEquals(7, music.level)
        duck.down(7, 2)
        music.level = 5
        duck.back()
        assertEquals(5, music.level)
        assertFalse(duck.change(4))
    }

    @Test fun onlyTheFirstTurnDownCounts() {
        duck.down(10, 3)
        duck.down(3, 1)
        assertEquals(3, music.level)
        duck.back()
        assertEquals(10, music.level)
    }
}
