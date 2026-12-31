package io.github.muserooms.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class VoicePercentTest {
    private val pcm = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).apply { shortArrayOf(-32768, -100, 0, 100, 32767).forEach(::putShort) }.array()

    @Test
    fun `the sound gets lower, both ways from the middle`() {
        val out = ByteBuffer.wrap(VoicePercent.of(pcm, 25)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(listOf(-8192, -25, 0, 25, 8191), List(5) { out.get(it).toInt() })
    }

    @Test
    fun `where nothing is tuned the sound stays untouched`() = assertSame(pcm, VoicePercent.of(pcm))
}
