package io.github.muserooms.phone.sound

import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerWakeTest {
    /** Scores what the test tells it to. */
    private class Scorer : WakeScorer {
        var score = 0f
        override fun feed(pcm24k: ShortArray) = score >= 0.5f
        override fun best() = score
    }

    private val block = ShortArray(320)
    private val room = Scorer()
    private val caller = Scorer()
    private var woken = 0
    private val wake = OwnerWake(room, caller) { woken++ }

    private fun roomSays(score: Float, at: Long) { room.score = score; wake.room(block, at) }
    private fun callerSays(score: Float, at: Long) { caller.score = score; wake.caller(block, at) }

    @Test
    fun `the owner wakes Muse, also while the caller talks of other things`() {
        roomSays(0.9f, at = 0)
        assertEquals(1, woken)
        callerSays(0.02f, at = 100)
        roomSays(0.9f, at = 110)
        assertEquals(2, woken)
    }

    @Test
    fun `the caller's Hey Muse out of the speaker does not`() {
        callerSays(0.9f, at = 1_000)
        roomSays(0.9f, at = 1_150)
        // Nor one the detector was not sure of.
        callerSays(0.2f, at = 10_000)
        roomSays(0.6f, at = 10_000 + OwnerWake.ECHO_MS)
        assertEquals(0, woken)
        roomSays(0.9f, at = 10_001 + OwnerWake.ECHO_MS)
        assertEquals(1, woken)
    }

    @Test
    fun `the log gets the best scores`() {
        roomSays(0.3f, at = 0)
        roomSays(0.1f, at = 20)
        callerSays(0.2f, at = 30)
        assertEquals(listOf(0.3f, 0.2f), listOf(wake.roomBest, wake.callerBest))
        wake.forgetBest()
        assertEquals(listOf(0f, 0f), listOf(wake.roomBest, wake.callerBest))
    }

    @Test
    fun `the caller's sound that still waits is looked at first`() {
        lateinit var late: OwnerWake
        late = OwnerWake(room, caller, { at -> caller.score = 0.9f; late.caller(block, at) }) { woken++ }
        room.score = 0.9f
        late.room(block, 20_000)
        assertEquals(0, woken)
    }
}
