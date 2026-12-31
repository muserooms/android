package io.github.muserooms.ui.standby

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicHoldTest {
    private var now = 1_000L
    private val hold = MusicHold { now }

    @Test fun musicShowsAgainWhenItStartsWellAfterTheCall() {
        hold.follow(true); hold.follow(false)
        now += MusicHold.GRACE_MS + 1
        hold.follow(false) // drawn again: the time since the call still counts from its end
        assertTrue(hold.held)
        hold.onMusic(true)
        assertFalse(hold.held)
    }

    @Test fun theRingtoneStartingAgainIsNotMusic() {
        hold.follow(true); hold.onMusic(true)
        hold.follow(false); hold.onMusic(true)
        assertTrue(hold.held)
    }

    @Test fun withoutACallNothingIsHeld() {
        hold.follow(false); hold.onMusic(true)
        assertFalse(hold.held)
    }

    @Test fun musicThatWentOnRightAfterTheCallShowsOnceItIsSure() {
        hold.onMusic(true); hold.follow(true); hold.onMusic(false)
        assertTrue(hold.follow(false))
        now += 2_000; hold.onMusic(true)
        assertTrue(hold.held)
        now += MusicHold.SETTLED_MS
        assertFalse(hold.held)
    }

    @Test fun whatFellSilentAfterTheCallStaysAway() {
        hold.follow(true); hold.follow(false); hold.onMusic(true); hold.onMusic(false)
        now += MusicHold.SETTLED_MS
        assertTrue(hold.held)
    }

    @Test fun askingForTheMusicShowsItButNotDuringTheCall() {
        hold.follow(true); hold.release()
        assertTrue(hold.held)
        hold.follow(false); hold.release()
        assertFalse(hold.held)
    }
}
