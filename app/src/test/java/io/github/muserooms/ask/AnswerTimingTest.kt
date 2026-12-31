package io.github.muserooms.ask

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerTimingTest {
    private var now = 10_000L
    private val timing = AnswerTiming { now }

    @Test fun `words that arrive as the question comes up were said before it`() {
        timing.asked()
        assertFalse(timing.counts())
        now += 1_500; assertFalse(timing.counts())
    }

    @Test fun `words that arrive later answer it`() {
        timing.asked()
        now += 2_000; assertTrue(timing.counts())
    }

    @Test fun `the next question starts anew`() {
        timing.asked()
        now += 10_000; timing.asked()
        assertFalse(timing.counts())
    }
}
