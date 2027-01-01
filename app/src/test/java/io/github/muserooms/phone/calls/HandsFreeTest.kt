package io.github.muserooms.phone.calls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which call "hang up" means. The states are Android's: 0 active, 1 held, 2 dialing, 3 alerting, 4 incoming, 5 waiting, 7 ended. */
class HandsFreeTest {
    private fun ends(vararg calls: Int) = HandsFree.theOneToEnd(calls.toList()) { it }

    @Test fun `the one the owner talks in, not the one on hold or waiting`() {
        assertEquals(0, ends(1, 0))
        assertEquals(0, ends(5, 0))
        assertEquals(0, ends(4, 0, 7))
    }

    @Test fun `one being made`() {
        assertEquals(2, ends(1, 2))
        assertEquals(3, ends(3))
    }

    @Test fun `nothing when none goes on`() = assertNull(ends(1, 7))

    private fun now(vararg calls: Int) = CallsNow(calls.toList()) { it }

    @Test fun `the call the owner talks in is named, not the one that rings beside it`() {
        assertEquals(0, now(4, 0).shown)
        assertEquals(4, now(4, 0).incoming)
        assertEquals(2, now(4, 2).shown)
        assertEquals(4, now(7, 4).shown)
    }

    @Test fun `a call that rings at the other end is still being made`() {
        assertEquals(3, now(3).dialing)
        assertNull(now(3).active)
    }

    @Test fun `a call that is over is none, one on hold is`() {
        assertEquals(0, now(7, 7).count)
        assertNull(now(7).shown)
        assertEquals(2, now(1, 0, 7).count)
    }

    /** Else the card would say that it is over, and it would come back without the owner's mute. */
    @Test fun `a call on hold goes on while there is no other`() {
        assertEquals(1, now(1).active)
        assertEquals(0, now(1, 0).active)
        assertNull("it rings", now(1, 4).active)
        assertNull("another is made", now(1, 2).active)
    }
}
