package io.github.muserooms.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneQuietTest {
    private class FakeSpeaker(override var muted: Boolean = false) : PhoneQuiet.Speaker {
        var pauses = 0
        var resumes = 0
        var playing = true
        override fun pauseMusic(): Boolean { pauses++; return playing }
        override fun resumeMusic() { resumes++ }
    }

    private val speaker = FakeSpeaker()
    private val steps = mutableListOf<() -> Unit>()
    private val quiet = PhoneQuiet(speaker) { _, step -> steps += step }
    private fun runSteps() { steps.toList().also { steps.clear() }.forEach { it() } }

    @Test fun theMusicComesBackAMomentAfterTheCall() {
        quiet.follow(true)
        assertTrue(speaker.muted)
        quiet.follow(false)
        assertTrue(speaker.muted)
        runSteps()
        assertFalse(speaker.muted)
        assertEquals(1, speaker.resumes)
    }

    @Test fun musicThatDidNotPlayStaysOff() {
        speaker.playing = false
        quiet.follow(true); quiet.follow(false); runSteps()
        assertEquals(0, speaker.resumes)
        speaker.playing = true
        quiet.follow(true); quiet.follow(false); runSteps()
        assertEquals(1, speaker.resumes)
    }

    @Test fun theGapBetweenTheRingAndTheAnsweredCallStaysQuiet() {
        quiet.follow(true); quiet.follow(false); quiet.follow(true)
        runSteps()
        assertTrue(speaker.muted)
        assertEquals(1, speaker.pauses)
        assertEquals(0, speaker.resumes)
        quiet.follow(false); runSteps()
        assertEquals(1, speaker.resumes)
    }

    @Test fun aRestartDuringACallDoesNotLeaveTheMusicMuted() {
        val left = FakeSpeaker(muted = true)
        PhoneQuiet(left) { _, _ -> }.recover()
        assertFalse(left.muted)
    }
}
