package io.github.muserooms.audio

import android.media.AudioManager
import android.media.FakeAudioManager
import android.os.Handler
import android.os.Looper
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The step of the voice call stream: with the music, with the caller, and never up while something trimmed for a lower step plays. */
@RunWith(RobolectricTestRunner::class)
class VoiceVolumeTest {
    private val audio = FakeAudioManager()
    private var keeps = false
    private val main = Handler(Looper.getMainLooper())
    private val volume = VoiceVolume({ keeps }, { main })
    private var step
        get() = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
        set(index) = audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, index, 0)
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    /** The step for the music at [level], once it is set. */
    private fun at(level: Int): Int { volume.follow(audio, level); pass(1_000); return step }

    @Test fun `a louder step comes once the voice before it has played`() {
        val low = at(2)
        volume.follow(audio, 14)
        pass(200)
        assertEquals(low, step)
        pass(200)
        assertTrue("$step above $low", step > low)
    }

    @Test fun `a louder step that waits is dropped when the volume goes down again`() {
        val low = at(2)
        volume.follow(audio, 14)
        pass(100)
        volume.follow(audio, 2)
        pass(1_000)
        assertEquals(low, step)
    }

    @Test fun `the caller is not at their level while a louder step waits, nor after the phone set its own`() {
        assertFalse("no phone call", volume.callerMoved(audio))
        at(2)
        volume.callLevel = 14
        volume.follow(audio, 2)
        assertTrue(volume.callerMoved(audio))
        pass(1_000)
        assertFalse(volume.callerMoved(audio))
        step = 1
        assertTrue(volume.callerMoved(audio))
    }

    /** The music in 15 steps of 3 dB, the voice in 5 of 12 dB, up to [voiceTop]. */
    private fun tellsLoudness(voiceTop: Float = 0f) {
        audio.loudness = { stream, index -> if (stream == AudioManager.STREAM_MUSIC) (index - 15) * 3f else voiceTop + (index - 5) * 12f }
    }

    @Test fun `between two steps the sound itself is trimmed`() {
        tellsLoudness()
        // One level above the music at 7: -21 dB, from a step with 10 dB to spare.
        assertEquals(5, at(7))
        assertEquals(-21f, volume.trimDb, 0.01f)
        // At the very top no step has that to spare.
        assertEquals(5, at(14))
        assertEquals(0f, volume.trimDb, 0.01f)
    }

    @Test fun `where the owner sets the call volume, the voice is only ever turned down`() {
        tellsLoudness(voiceTop = -6f)
        at(14)
        assertEquals("elsewhere it is turned up to the music", 6f, volume.trimDb, 0.01f)
        keeps = true
        step = 3
        val trims = (0..15).map { assertEquals(3, at(it)); volume.trimDb }
        assertTrue("$trims", trims.all { it <= 0f } && trims.any { it < 0f })
    }
}
