package io.github.muserooms.talk.quick

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The device and Muse hear the same words: the next song comes once. */
class MusicOnceTest {
    private var now = 0L
    private val once = MusicOnce { now }

    @Test fun museDoesNotRepeatWhatTheDeviceRan() {
        now = 2_000L
        assertTrue(once.deviceMayRun("media.next", callStartedAt = 1_000L))
        now = 3_000L
        assertFalse(once.museMayRun("media.next"))
        assertTrue("it only looks", once.museMayRun("media.now_playing"))
        now = 2_000L + MusicOnce.GUARD_MS
        assertTrue(once.museMayRun("media.next"))
    }

    @Test fun deviceDoesNotRepeatWhatMuseRan() {
        now = 1_500L
        assertTrue(once.museMayRun("media.next"))
        now = 2_000L
        assertFalse(once.deviceMayRun("media.next", callStartedAt = 1_000L))
    }

    @Test fun whatMuseRanInACallBeforeDoesNotCount() {
        now = 500L
        assertTrue(once.museMayRun("media.next"))
        now = 2_000L
        assertTrue(once.deviceMayRun("media.next", callStartedAt = 1_000L))
    }
}
