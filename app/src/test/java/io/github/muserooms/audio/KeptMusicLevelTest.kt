package io.github.muserooms.audio

import io.github.muserooms.FakeContext
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The music's level over a restart of the app. */
class KeptMusicLevelTest {
    private val app = FakeContext(File("unused"))
    /** As after a restart: nothing but what is on the disk. */
    private val kept get() = KeptMusicLevel(app)

    @Test fun `a level from before a call is told once`() {
        kept.ducked(10, 4)
        assertEquals(10 to 4, kept.takeDucked())
        assertNull(kept.takeDucked())
    }

    @Test fun `music that is back leaves nothing to bring back`() {
        kept.ducked(10, 4); kept.ducked(null, 4)
        kept.faded(9); kept.faded(null)
        assertNull(kept.takeDucked())
        assertNull(kept.takeFaded())
    }

    @Test fun `a call and a fade do not mix`() {
        kept.ducked(10, 4); kept.faded(7)
        assertEquals(7, kept.takeFaded())
        assertNull(kept.takeFaded())
        assertEquals(10 to 4, kept.takeDucked())
    }

    @Test fun `room for the voice is made once`() {
        assertTrue(kept.firstForRoom())
        assertFalse(kept.firstForRoom())
    }
}
