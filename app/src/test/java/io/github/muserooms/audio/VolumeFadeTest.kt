package io.github.muserooms.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VolumeFadeTest {
    private var now = 0L
    private val steps = mutableListOf<Pair<Long, () -> Unit>>()
    private val levels = mutableListOf(8)
    private var stopped = 0
    private var playing = true
    private val fade = VolumeFade({ levels.last() }, { levels += it }, { ms, step -> steps += now + ms to step })

    private fun out() = fade.out({ playing }) { stopped++ }

    private fun pass(ms: Long) {
        val end = now + ms
        while (true) {
            val next = steps.filter { it.first <= end }.minByOrNull { it.first } ?: break
            steps -= next
            now = next.first
            next.second()
        }
        now = end
    }

    @Test
    fun `the music goes down before it stops and comes back in silence`() {
        out()
        pass(VolumeFade.FADE_MS - 1)
        assertEquals(listOf(8, 7, 6, 5, 4, 3, 2, 1, 0), levels)
        assertEquals(0, stopped)
        assertEquals(8, fade.level)
        pass(1)
        assertEquals(1, stopped)
        pass(300)  // the player still plays: not back yet
        playing = false
        pass(VolumeFade.TAIL_MS - 1)
        assertEquals(0, levels.last())
        pass(VolumeFade.POLL_MS + 1)
        assertEquals(8, levels.last())
        assertNull(fade.level)
    }

    @Test
    fun `a player that does not stop gets its level back`() {
        out()
        pass(5_000)
        assertEquals(8, levels.last())
    }

    @Test
    fun `a level set meanwhile is the one it comes back to`() {
        out()
        pass(100)
        fade.level = 3
        playing = false
        pass(5_000)
        assertEquals(3, levels.last())
    }

    @Test
    fun `asked twice it stops once`() {
        out()
        pass(100)
        out()
        playing = false
        pass(5_000)
        assertEquals(1, stopped)
        assertEquals(8, levels.last())
    }

    @Test
    fun `finish stops at once`() {
        out()
        pass(100)
        fade.finish()
        assertEquals(1, stopped)
        assertEquals(8, levels.last())
        pass(5_000)
        assertEquals(1, stopped)
    }

    @Test
    fun `played again before the stop it is not stopped`() {
        out()
        pass(100)
        fade.cancel()
        pass(5_000)
        assertEquals(0, stopped)
        assertEquals(8, levels.last())
    }

    @Test
    fun `silent music stops at once`() {
        levels += 0
        out()
        assertEquals(1, stopped)
        assertNull(fade.level)
    }
}
