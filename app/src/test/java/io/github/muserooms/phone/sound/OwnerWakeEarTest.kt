package io.github.muserooms.phone.sound

import io.github.muserooms.voice.WakeEar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The wake word in a call, on its own threads: a detector that fails must neither hurt the call nor let the caller wake Muse. */
class OwnerWakeEarTest {
    private val closed = CountDownLatch(2)
    private val woken = AtomicInteger()
    private val awake = CountDownLatch(1)
    private val told = CountDownLatch(1)

    /** Hears the word in any sound that is not silent; [broken] fails instead. */
    private inner class Detector(private val broken: Boolean = false) : WakeEar {
        override fun reset() = Unit
        override fun feed(pcm24k: ShortArray, frames: Int): Boolean {
            check(!broken) { "no memory" }
            return pcm24k.any { it > 1_000 }
        }
        override fun takePeakScore() = 0f
        override fun close() = closed.countDown()
    }

    private fun ear(vararg detectors: WakeEar?): OwnerWakeEar {
        val left = ArrayDeque(detectors.toList())
        // Opened one after the other on the same thread: the room's first, then the caller's.
        return OwnerWakeEar({ left.removeFirst() ?: error("cannot be read") }, { woken.incrementAndGet(); awake.countDown() }) {
            if (it.startsWith("no wake word")) told.countDown()
        }
    }

    private fun CountDownLatch.comes() = assertTrue(await(10, TimeUnit.SECONDS))
    private val word = ShortArray(320) { 8_000 }

    @Test fun `the owner's word wakes, and the detectors go with the call`() {
        val ear = ear(Detector(), Detector())
        ear.room(word)
        awake.comes()
        ear.close()
        closed.comes()
    }

    @Test fun `without a detector the call just goes on`() {
        val ear = ear(null)
        told.comes()
        repeat(1_000) { ear.room(word); ear.caller(word) }
        ear.close()
        assertEquals(0, woken.get())
    }

    @Test fun `once the caller's end is not looked at nothing wakes any more`() {
        val ear = ear(Detector(), Detector(broken = true))
        ear.caller(ShortArray(320))
        told.comes()
        closed.comes()
        ear.room(word)
        assertEquals(0, woken.get())
        ear.close()
    }
}
