package io.github.muserooms.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipTest {
    private val sound = ByteArray(200) { it.toByte() }

    private fun chunk(id: String, body: ByteArray, size: Int = body.size): ByteArray =
        ByteBuffer.allocate(8 + body.size + (body.size and 1)).order(ByteOrder.LITTLE_ENDIAN).put(id.toByteArray()).putInt(size).put(body).array()

    private fun format(channels: Int = 1, bits: Int = 16, rate: Int = 1_000) = chunk("fmt ", ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate * channels * bits / 8).putShort((channels * bits / 8).toShort()).putShort(bits.toShort()).array())

    private fun wav(vararg chunks: ByteArray): ByteArray = chunk("RIFF", "WAVE".toByteArray() + chunks.fold(ByteArray(0)) { all, c -> all + c })

    @Test
    fun `a sound is read with its rate, past what else the file holds`() {
        // An odd chunk is followed by one byte that does not count.
        val clip = Clip.ofWav(wav(chunk("LIST", ByteArray(5)), format(), chunk("data", sound)))!!
        assertArrayEquals(sound, clip.pcm)
        assertEquals(1_000, clip.sampleRate)
        assertEquals("100 samples at 1000 a second", 100L, clip.ms)
    }

    @Test
    fun `a file cut short gives what is there`() =
        assertArrayEquals(sound, Clip.ofWav(wav(format(), chunk("data", sound, size = 5_000)))!!.pcm)

    @Test
    fun `what would sound wrong is not taken`() {
        assertNull("stereo", Clip.ofWav(wav(format(channels = 2), chunk("data", sound))))
        assertNull("8 bits", Clip.ofWav(wav(format(bits = 8), chunk("data", sound))))
        assertNull("no format before the sound", Clip.ofWav(wav(chunk("data", sound))))
        assertNull("no sound", Clip.ofWav(wav(format())))
        assertNull("not a WAV file", Clip.ofWav("ID3 something else".toByteArray()))
        assertNull("empty", Clip.ofWav(ByteArray(0)))
    }
}
