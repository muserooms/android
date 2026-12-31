package io.github.muserooms.wake

import io.github.muserooms.device.StereoMicTuning
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneChannelTest {
    private fun channel(right: Boolean = true) = OneChannel(StereoMicTuning(right, mostGain = 10.0))
    /** One frame with [left] and [right] as functions of the sample. */
    private fun frame(left: (Int) -> Double = { 0.0 }, right: (Int) -> Double = { 0.0 }) =
        ShortArray(OneChannel.FRAME * 2) { (if (it % 2 == 0) left(it / 2) else right(it / 2)).toInt().toShort() }
    private fun tone(hz: Int, height: Double): (Int) -> Double = { height * sin(2 * PI * hz * it / 48_000) }
    private fun samples(pcm: ByteArray) = ShortArray(pcm.size / 2).also { ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }

    @Test
    fun `a tone keeps its pitch and gets louder, in the frames the app expects`() {
        for (hz in listOf(600, 1450)) {
            val channel = channel()
            repeat(2) { channel.feed(frame(right = tone(hz, 800.0))) }
            val out = channel.feed(frame(right = tone(hz, 800.0)))
            assertEquals(1920, out.size)
            val pcm = samples(out)
            assertEquals(hz / 25, (1 until pcm.size).count { pcm[it - 1] < 0 && pcm[it] >= 0 })
            assertTrue("${pcm.max()}", pcm.max() in 7400..8300)
        }
    }

    @Test
    fun `only the channel chosen is heard`() {
        val left = frame(left = tone(600, 800.0))
        assertTrue(channel(right = true).feed(left).all { it.toInt() == 0 })
        assertTrue(samples(channel(right = false).feed(left)).any { abs(it.toInt()) > 1000 })
    }

    @Test
    fun `a loud voice is not cut off, and quiet comes back slowly`() {
        val channel = channel()
        val loud = samples(channel.feed(frame(right = tone(600, 20_000.0))))
        assertTrue("${loud.max()}", loud.max() < 29_000)
        val after = samples(channel.feed(frame(right = tone(600, 800.0)))).takeLast(400).max()
        repeat(80) { channel.feed(frame(right = tone(600, 800.0))) }
        val later = samples(channel.feed(frame(right = tone(600, 800.0)))).max()
        assertTrue("$after, then $later", after < 2_000 && later > 7_000)
    }

    @Test
    fun `a steady offset is not sound`() {
        val channel = channel()
        repeat(3) { channel.feed(frame(right = { 32_767.0 })) }
        assertTrue(channel.feed(frame(right = { 32_767.0 })).all { it.toInt() == 0 })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `half a frame is refused`() { channel().feed(ShortArray(100)) }
}
