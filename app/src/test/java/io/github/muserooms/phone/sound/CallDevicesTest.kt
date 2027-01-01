package io.github.muserooms.phone.sound

import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.MicLoan
import java.io.IOException
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowAudioRecord
import org.robolectric.shadows.ShadowAudioTrack

/** The Echo Show's microphone and speaker as a phone call uses them, on Robolectric's. */
@RunWith(RobolectricTestRunner::class)
class CallDevicesTest {
    private val loan = MicLoan()

    @After
    fun done() {
        ShadowAudioRecord.clearSource()
        ShadowAudioTrack.enableIllegalStateOnPlay(false)
    }

    /** A microphone that gives so many samples at each read, then an error. */
    private fun mic(vararg counts: Int) {
        val left = counts.toMutableList()
        ShadowAudioRecord.setSource(object : ShadowAudioRecord.AudioRecordSource {
            override fun readInShortArray(audioData: ShortArray, offset: Int, size: Int, isBlocking: Boolean): Int {
                assertTrue(isBlocking)
                val count = left.removeFirstOrNull() ?: return -3
                audioData.fill(7, offset, offset + count)
                return count
            }
        })
    }

    @Test
    fun `the call borrows the microphone, and gives it back`() {
        mic(CallSound.RATE / 50, 100)
        val open = EchoMic(loan)
        assertTrue(loan.wanted)
        assertEquals("20 ms", CallSound.RATE / 50, open.read()!!.size)
        assertEquals("a short block is not filled up with silence", List(100) { 7.toShort() }, open.read()!!.toList())
        assertNull("it stopped", open.read())
        open.close()
        assertFalse(loan.wanted)
    }

    /** Robolectric's speaker takes no 16-bit samples, so this is about the speaker's own part: it opens, measures and closes. */
    @Test
    fun `the speaker measures how loud the caller is, and closes`() {
        val speaker = EchoSpeaker(CallVolume({ null }))
        assertTrue(speaker.report, "caller null dB" in speaker.report)
        repeat(100) { block -> speaker.play(ShortArray(CallSound.RATE / 50) { i -> (3_000 * sin((block * 320 + i) * 0.1)).toInt().toShort() }) }
        assertTrue(speaker.report, Regex("caller -2[0-9] dB, up by [0-9]+ dB").containsMatchIn(speaker.report))
        speaker.close()
    }

    @Test
    fun `a speaker that does not start is not kept`() {
        ShadowAudioTrack.enableIllegalStateOnPlay(true)
        assertThrows(IllegalStateException::class.java) { EchoSpeaker(CallVolume({ null })) }
    }

    /** Any other Android has no callaudio: the call is then the phone's own. */
    @Test
    fun `without the Echo Show's service there is no pipe`() {
        assertFalse(CallAudioSocket.installed())
        assertThrows(IOException::class.java) { CallAudioSocket() }
    }
}
