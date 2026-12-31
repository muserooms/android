package io.github.muserooms.phone.sound

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class CallSoundTest {
    private fun tone(hz: Int, rate: Int, count: Int, loud: Double) =
        ShortArray(count) { (loud * sin(2 * PI * hz * it / rate)).toInt().toShort() }

    /** The peak once the filters have settled. */
    private fun ShortArray.peak() = drop(size / 2).maxOf { abs(it.toInt()) }

    @Test
    fun theMicReachesThePhoneTwiceAsLoud() {
        val out = MicToPhone().convert(tone(1_000, 16_000, 16_000, 5_000.0))
        assertEquals(16_000, out.size)
        assertTrue("${out.peak()}", out.peak() in 9_000..10_200)
    }

    @Test
    fun aLoudVoiceIsRoundedOffNotWrapped() {
        val out = MicToPhone().convert(tone(1_000, 16_000, 16_000, 32_000.0))
        assertTrue("${out.peak()}", out.peak() in 27_000..30_000)
    }

    @Test
    fun theCallerKeepsTheirLoudnessAtTheSpeaker() {
        val out = PhoneToSpeaker().convert(tone(1_000, 16_000, 16_000, 10_000.0))
        assertEquals(48_000, out.size)
        assertTrue("${out.peak()}", out.peak() in 9_500..10_500)
    }

    @Test
    fun theTopOfTheVoiceStaysClearBothWays() {
        for (hz in listOf(300, 3_300, 5_000, 6_900)) {
            val heard = PhoneToSpeaker().convert(tone(hz, 16_000, 16_000, 10_000.0)).peak()
            assertTrue("caller at $hz Hz: $heard", heard in 9_700..10_300)
            val sent = MicToPhone(gain = 1.0).convert(tone(hz, 16_000, 16_000, 3_000.0)).peak()
            assertTrue("room at $hz Hz: $sent", sent in 2_850..3_100)
        }
    }

    @Test
    fun blocksOfAnySizeMakeTheSameSound() {
        val sound = tone(700, 16_000, 3_200, 8_000.0)
        val whole = MicToPhone().convert(sound)
        val parts = MicToPhone()
        val joined = listOf(0..99, 100..961, 962..3_199).flatMap { parts.convert(sound.sliceArray(it)).asList() }
        assertArrayEquals(whole, joined.toShortArray())
    }
}
