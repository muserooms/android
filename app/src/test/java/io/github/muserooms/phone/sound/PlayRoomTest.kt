package io.github.muserooms.phone.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayRoomTest {
    @Test
    fun growsOnlyWhenTheSoundBreaksOffAndNotForever() {
        val room = PlayRoom(step = 768, most = 3_000, settle = 0)
        assertEquals(1_536, room.frames)
        assertFalse(room.follow(0))
        assertTrue(room.follow(1))
        assertFalse(room.follow(1))
        assertEquals(2_304, room.frames)
        assertTrue(room.follow(4))
        assertEquals(3_000, room.frames)
        assertTrue(room.follow(5))
        assertEquals(3_000, room.frames)
    }

    @Test
    fun anUnevenStartDoesNotCount() {
        val room = PlayRoom(step = 768, most = 3_000, settle = 2)
        assertTrue(room.follow(1))
        assertFalse(room.follow(1))
        assertEquals(1_536, room.frames)
        assertTrue(room.follow(2))
        assertEquals(2_304, room.frames)
    }
}
