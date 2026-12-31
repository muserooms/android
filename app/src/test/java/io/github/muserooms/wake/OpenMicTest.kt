package io.github.muserooms.wake

import io.github.muserooms.device.MicTuning
import io.github.muserooms.device.StereoMicTuning
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowAudioRecord

/** The microphone as each model opens it, on Robolectric's. */
@RunWith(RobolectricTestRunner::class)
class OpenMicTest {
    private val stereo = MicTuning(StereoMicTuning(right = true, mostGain = 4.0))

    @After
    fun done() = ShadowAudioRecord.clearSource()

    /** Gives [atOnce] samples at a time: the left ones loud, the right ones quiet. */
    private fun mic(atOnce: Int, reads: Int = Int.MAX_VALUE): () -> Int {
        var asked = 0
        ShadowAudioRecord.setSource(object : ShadowAudioRecord.AudioRecordSource {
            override fun readInShortArray(audioData: ShortArray, offset: Int, size: Int, isBlocking: Boolean): Int {
                if (asked++ >= reads) return -6
                val count = minOf(atOnce, size)
                for (i in offset until offset + count) audioData[i] = if (i % 2 == 0) 20_000 else if (i / 2 % 100 < 50) 100 else -100
                return count
            }
        })
        return { asked }
    }

    private fun peak(frame: ByteArray) = (0 until frame.size / 2).maxOf { kotlin.math.abs((frame[it * 2].toInt() and 0xFF) or (frame[it * 2 + 1].toInt() shl 8)) }

    @Test
    fun `in stereo a frame is put together from what the device gives, and has only the good channel`() = runBlocking {
        val asked = mic(atOnce = 1_000)
        MicOpener(stereo).open().use { mic ->
            repeat(3) { assertEquals("40 ms at 24 kHz, 16 bits", 24_000 * 40 / 1_000 * 2, mic.nextFrame().size) }
            val peak = peak(mic.nextFrame())
            assertTrue("the quiet one, made louder: $peak", peak in 200..1_000)
        }
        assertEquals("3840 samples in four reads", 16, asked())
    }

    @Test
    fun `a microphone that stops is told, so that it is opened anew`() {
        mic(atOnce = 3_840, reads = 1)
        val open = MicOpener(stereo).open()
        runBlocking { open.nextFrame() }
        assertThrows(IOException::class.java) { runBlocking { open.nextFrame() } }
        open.close()
    }
}
