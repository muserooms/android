package io.github.muserooms.talk

import io.github.muserooms.muse.protocol.VoicePcmSink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** How loud Muse is at the moment it is heard, for what moves with her voice. The clock of these tests stands at 0. */
class VoiceLevelTest {
    private val sink = object : VoicePcmSink {
        var written: ByteArray? = null
        var flushed = 0
        override val queueCapacityBytes = 48_000
        override var queuedBytes = 0
        override fun write(pcm: ByteArray): Int { written = pcm; queuedBytes += pcm.size; return queuedBytes }
        override fun flush(): Int { flushed++; return queuedBytes.also { queuedBytes = 0 } }
    }
    private val tap = VoiceLevel.Tap(sink)

    @After fun quiet() = VoiceLevel.clear()

    /** [ms] of one steady loudness. */
    private fun sound(loudness: Int, ms: Int = 100) = ByteArray(ms * 48) { i -> (if (i % 2 == 0) loudness else loudness shr 8).toByte() }

    @Test fun eachPartCountsWhenItSoundsNotWhenItIsQueued() {
        sink.queuedBytes = 48 * 100
        val first = sound(1_000)
        assertEquals(48 * 200, tap.write(first))
        assertSame("the sound itself is not touched", first, sink.written)
        tap.write(sound(-2_000))
        assertEquals("still queued", 0f, VoiceLevel.current(99), 0f)
        assertEquals(0.25f, VoiceLevel.current(100), 0.001f)
        assertEquals(0.25f, VoiceLevel.current(199), 0.001f)
        assertEquals(0.5f, VoiceLevel.current(200), 0.001f)
        assertEquals("quiet again after the last", 0f, VoiceLevel.current(360), 0f)
    }

    @Test fun itEndsAtFullAndSilenceIsNone() {
        sink.queuedBytes = 48 * 10
        tap.write(sound(20_000))
        tap.write(sound(0))
        tap.write(ByteArray(0))
        assertEquals(1f, VoiceLevel.current(10), 0f)
        assertEquals(0f, VoiceLevel.current(110), 0f)
    }

    @Test fun whatIsCutOffIsNotShownAnyMore() {
        sink.queuedBytes = 48 * 10
        tap.write(sound(4_000))
        tap.flush()
        assertEquals(1, sink.flushed)
        assertEquals(0f, VoiceLevel.current(10), 0f)
    }
}
