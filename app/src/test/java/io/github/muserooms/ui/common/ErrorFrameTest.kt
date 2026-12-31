package io.github.muserooms.ui.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorFrameTest {
    @Test fun showsOnlyAtFirst() {
        assertTrue(errorFrameShows(true, 1_000, 1_000))
        assertTrue(errorFrameShows(true, 1_000, 1_000 + ERROR_FRAME_MS - 1))
        assertFalse(errorFrameShows(true, 1_000, 1_000 + ERROR_FRAME_MS))
    }

    @Test fun neverWithoutAnError() {
        assertFalse(errorFrameShows(false, 1_000, 1_000))
    }
}

class TalkFlipTest {
    @Test fun onlySoonAfterTheTap() {
        org.junit.Assert.assertTrue(talkFlipDue(1_000, 1_000 + TALK_FLIP_MS - 1))
        org.junit.Assert.assertFalse(talkFlipDue(1_000, 1_000 + TALK_FLIP_MS))
        org.junit.Assert.assertFalse(talkFlipDue(0, 10))
    }
}
