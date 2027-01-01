package io.github.muserooms.audio

import io.github.muserooms.muse.protocol.VoicePcmSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Muse's voice on its way to the speaker: as loud as the music, from its first word in the next conversation. */
@RunWith(RobolectricTestRunner::class)
class LoudVoiceTest {
    private class Speaker : VoicePcmSink {
        val heard = mutableListOf<ByteArray>()
        override val queueCapacityBytes = 9_600
        override val queuedBytes = 960
        override fun write(pcm: ByteArray): Int { heard += pcm; return queuedBytes }
        override fun flush() = 0
    }

    private val volume = CallVolume({ null })

    private fun frame(n: Int, top: Int) = ByteBuffer.allocate(960).order(ByteOrder.LITTLE_ENDIAN).also { b ->
        for (i in 0 until 480) b.putShort((top * sin((n * 480 + i) * 0.05)).toInt().toShort())
    }.array()
    private fun top(pcm: ByteArray) = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().let { s -> (0 until s.remaining()).maxOf { abs(s[it].toInt()) } }

    @Test
    fun `a quiet voice goes up, and the next conversation begins where this one ended`() {
        val first = Speaker()
        LoudVoice(first, volume).run { for (n in 0 until 500) assertEquals(960, write(frame(n, 1_500))); ended() }
        val loud = top(first.heard.last())
        assertTrue("$loud", loud > 3_000)
        val second = Speaker()
        LoudVoice(second, volume).run { for (n in 0 until 3) write(frame(n, 1_500)) }
        assertTrue("${top(second.heard.last())} of $loud from the start", top(second.heard.last()) > loud * 0.8)
    }

    @Test
    fun `a conversation without a word teaches nothing`() {
        val before = volume.clipVolume()
        LoudVoice(Speaker(), volume).ended()
        LoudVoice(Speaker(), volume).run { repeat(20) { write(ByteArray(960)) }; ended() }
        assertEquals(before, volume.clipVolume(), 0f)
    }

    /** A player's own volume ends at 1. */
    @Test
    fun `a recorded voice is turned down but never over`() {
        assertEquals(1f, playerVolume(6f), 0f)
        assertEquals(0.5f, playerVolume(-6f), 0.01f)
        assertTrue(volume.clipVolume() in 0f..1f)
    }
}
