package io.github.muserooms.music.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicStreamTest {
    private val stream = MusicStream()

    @Test
    fun `music that fell silent is paused, and plays again, whatever the phone said last`() {
        assertEquals("playing", stream.follow("playing", 1_000, true, 5_000))
        assertEquals("playing", stream.follow("playing", 1_000, false, 6_000))
        assertEquals("paused", stream.follow("playing", 1_000, false, 8_500))
        assertEquals("playing", stream.follow("playing", 1_000, true, 10_000))
    }

    @Test
    fun `music that began after the last pause plays, but the end of what was paused does not`() {
        stream.follow("playing", 1_000, true, 1_000)
        assertEquals("paused", stream.follow("paused", 5_000, true, 9_000))
        stream.follow("paused", 5_000, false, 9_500)
        assertEquals("paused", stream.follow("paused", 5_000, true, 20_000))
        assertEquals("playing", stream.follow("paused", 5_000, true, 22_500))
    }

    @Test
    fun `the gap between tracks is no pause`() {
        stream.follow("playing", 1_000, true, 1_000)
        stream.follow("playing", 1_000, false, 5_000)
        assertEquals("playing", stream.follow("playing", 1_000, false, 7_000))
        assertEquals("playing", stream.follow("playing", 1_000, true, 7_100))
    }

    @Test
    fun `a new word from the phone gives the sound time to follow`() {
        stream.follow("paused", 1_000, false, 2_000)
        assertEquals("playing", stream.follow("playing", 60_000, false, 60_000))
        assertEquals("paused", stream.follow("playing", 60_000, false, 62_500))
    }

    @Test
    fun `without a way to tell, the phone is believed`() {
        assertEquals("playing", stream.follow("playing", 1_000, null, 9_000))
        assertEquals("playing", stream.follow("playing", 1_000, null, 99_000))
        assertEquals("unknown", stream.follow("unknown", 0, true, 99_000))
    }
}
