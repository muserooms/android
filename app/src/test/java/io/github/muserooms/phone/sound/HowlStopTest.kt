package io.github.muserooms.phone.sound

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HowlStopTest {
    private val rate = CallSound.RATE
    private val block = rate * 16 / 1_000

    /** Something like a voice: a pitch that moves, with overtones, in syllables. */
    private fun voice(seconds: Int, peak: Double, pitch: Double = 140.0): ShortArray {
        var phase = 0.0
        return ShortArray(seconds * rate) { i ->
            val t = i / rate.toDouble()
            phase += 2 * PI * pitch * (1 + 0.12 * sin(2 * PI * 1.7 * t)) / rate
            val syllable = maxOf(0.0, sin(2 * PI * 3 * t))
            (peak * syllable * (1..12).sumOf { sin(phase * it) / it } / 2).toInt().toShort()
        }
    }

    private fun tone(hz: Double, seconds: Int, loud: (Double) -> Double) =
        ShortArray(seconds * rate) { (loud(it / rate.toDouble()) * sin(2 * PI * hz * it / rate)).toInt().toShort() }

    private fun ShortArray.blocks() = asList().chunked(block) { it.toShortArray() }

    /** The caller's phone hears our speaker 0.3 s later, [back] times as loud. Returns the last second's loudness. */
    private fun around(back: Double, howl: HowlStop?): Float {
        val random = Random(1)
        val played = ArrayDeque(List(rate * 3 / 10) { 0.0 })
        val talk = voice(30, 6_000.0)
        val end = mutableListOf<Short>()
        // The room and the phone favour one tone.
        var y1 = 0.0
        var y2 = 0.0
        talk.blocks().forEachIndexed { n, spoken ->
            val heard = ShortArray(spoken.size) { i ->
                val x = played.removeFirst()
                val y = 0.0296 * x + 1.7554 * y1 - 0.9025 * y2  // 1 kHz, 0.95
                y2 = y1; y1 = y
                val voice = if (n * block < 3 * rate) spoken[i].toDouble() else 0.0
                (voice + back * y * 0.7 + random.nextDouble(-20.0, 20.0)).toInt().coerceIn(-32_768, 32_767).toShort()
            }
            howl?.pass(heard)
            heard.forEach { played.addLast(it.toDouble()) }
            if (n * block > 29 * rate) end += heard.asList()
        }
        return Loudness.of(end.toShortArray())
    }

    @Test fun aHowlIsStopped() {
        assertTrue("howls without it", around(2.6, null) > -15)
        for (back in listOf(2.6, 3.0, 3.5)) {
            val left = around(back, HowlStop())
            assertTrue("$back times: $left dB", left < -35)
        }
    }

    @Test fun aVoiceIsLeftAsItIs() {
        for (pitch in listOf(110.0, 220.0, 330.0)) {
            val before = voice(5, 12_000.0, pitch)
            val after = before.blocks().onEach(HowlStop()::pass).flatMap { it.asList() }.toShortArray()
            assertArrayEquals("$pitch Hz", before, after)
        }
    }

    @Test fun aRingingToneIsLeftAsItIs() {
        val found = mutableListOf<String>()
        val stop = HowlStop { found += it }
        tone(400.0, 4) { t -> if (t % 2 < 1) 8_000.0 else 0.0 }.blocks().forEach(stop::pass)
        assertEquals(emptyList<String>(), found)
    }

    /** An answering machine's beep once made the voice after it dull. */
    @Test fun aVoiceAfterABeepLosesLittle() {
        val stop = HowlStop()
        repeat(3) {
            tone(824.0, 1) { 32_000.0 }.blocks().forEach(stop::pass)
            ShortArray(rate / 2).blocks().forEach(stop::pass)
        }
        fun after(hz: Double): Float {
            val sound = tone(hz, 1) { 3_000.0 }.blocks().onEach(stop::pass).flatMap { it.asList() }
            return Loudness.of(sound.drop(rate / 2).toShortArray()) - Loudness.of(tone(hz, 1) { 3_000.0 })
        }
        assertEquals(-8f, after(824.0), 1f)
        for (hz in listOf(200.0, 500.0, 1_200.0, 3_000.0)) assertEquals("$hz Hz", 0f, after(hz), 1f)
    }
}
