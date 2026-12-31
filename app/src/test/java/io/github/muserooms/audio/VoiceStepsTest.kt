package io.github.muserooms.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceStepsTest {
    /** The Echo Show 5's speaker. */
    private val music = listOf(-96f, -52.6f, -46.3f, -40f, -36.2f, -32.3f, -28.5f, -24.7f, -20.8f, -17.5f, -14.2f, -11.3f, -8.5f, -5.7f, -2.8f, 0f)
    private val voice = listOf(-58f, -37.1f, -22.8f, -10.6f, 0f)
    private val steps = VoiceSteps(music, voice, 1)

    @Test fun trimMakesUpForTheFewSteps() {
        for (level in 1..14) {
            val step = steps.of(level)
            assertEquals(music[level + 1], voice[step.index - 1] + step.trimDb, 0.01f)
        }
    }

    @Test fun museHasRoomToBeLouder() {
        for (level in 1..11) assertTrue("level $level", steps.of(level).trimDb <= -VoiceSteps.ROOM_DB || steps.of(level).index == 5)
        assertEquals(3, steps.of(3).index)
        assertEquals(VoiceSteps.Step(5, 0f), steps.of(14))
    }

    @Test fun neverBelowTheLowestStep() {
        val quiet = VoiceSteps(music.map { it - 20f }, voice, 1)
        val muse = quiet.of(0)
        assertEquals(-58f, voice[muse.index - 1] + muse.trimDb, 0.01f)
    }

    @Test fun byShareWhenAndroidTellsNothing() {
        val blind = VoiceSteps(List(16) { null }, List(7) { null }, 1)
        assertEquals(VoiceSteps.Step(7, 0f), blind.of(14))
        assertEquals(VoiceSteps.Step(4, 0f), blind.of(7))
        assertEquals(VoiceSteps.Step(1, 0f), blind.of(0))
        assertEquals(1, VoiceSteps(List(16) { null }, voice, 1).of(1).index)
    }
}
