package io.github.muserooms.audio

import android.app.Application
import android.media.AudioTrack
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowAudioTrack

/** The short sounds around a conversation: Meta's when the app has them, else its own notes. */
@RunWith(RobolectricTestRunner::class)
class EarconPlayerTest {
    private class Sound(val pcm: ByteArray, val rate: Int) { val ms get() = pcm.size / 2 * 1_000L / rate }
    private val played = LinkedBlockingQueue<Sound>()
    private val listener = ShadowAudioTrack.OnAudioDataWrittenListener { _: AudioTrack, data, format -> played += Sound(data, format.sampleRate) }
    private val earcons = EarconPlayer { 1f }
    private val app: Application = RuntimeEnvironment.getApplication()

    @Before
    fun start() { ShadowAudioTrack.addAudioDataListener(listener) }

    @After
    fun done() { ShadowAudioTrack.removeAudioDataListener(listener) }

    private fun next(): Sound? = played.poll(3, TimeUnit.SECONDS)
    private fun Sound.samples() = List(pcm.size / 2) { (pcm[it * 2].toInt() and 0xFF) or (pcm[it * 2 + 1].toInt() shl 8) }

    @Test
    fun `without the clips there are notes, that begin and end without a click`() {
        earcons.playWakeChime()
        val wake = next()!!
        assertEquals("the microphone is deaf for as long", earcons.wakeChimeDurationMs(), wake.ms)
        earcons.playReadyChime()
        earcons.playEndChime()
        for (sound in listOf(wake, next()!!, next()!!)) {
            val samples = sound.samples()
            assertTrue("it can be heard", samples.max() > 5_000)
            assertTrue("${samples.first()} to ${samples.last()}", samples.first() in -50..50 && samples.last() in -50..50)
        }
    }

    @Test
    fun `with the clips those play, and nothing more once the conversation is ready`() {
        earcons.loadClips(app)
        earcons.playWakeChime()
        val wake = next()!!
        assertEquals(earcons.wakeChimeDurationMs(), wake.ms)
        earcons.playReadyChime()
        earcons.playEndChime()
        val end = next()!!
        assertTrue("another sound", !end.pcm.contentEquals(wake.pcm))
        earcons.playWakeChime()
        assertArrayEquals("again the same", wake.pcm, next()!!.pcm)
        assertNull(played.poll())
    }

    /** The speaker is taken by nobody for long: one that does not start is let go, and the next sound plays. */
    @Test
    fun `a sound that cannot play does not stop the next`() {
        ShadowAudioTrack.enableIllegalStateOnPlay(true)
        try { earcons.playStepChime(); next() } finally { Thread.sleep(50); ShadowAudioTrack.enableIllegalStateOnPlay(false) }
        earcons.playStepChime()
        assertTrue(next()!!.ms > 100)
    }
}
