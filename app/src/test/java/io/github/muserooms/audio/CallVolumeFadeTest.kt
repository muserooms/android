package io.github.muserooms.audio

import android.app.Application
import android.media.AudioManager
import android.os.Looper
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The music fading out on the device's own volume: what [MusicFade] decides is tested there. */
@RunWith(RobolectricTestRunner::class)
class CallVolumeFadeTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val audio = app.getSystemService(AudioManager::class.java)
    private var playing = true
    private var stopped = 0
    private val level get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    @Before
    fun start() = audio.setStreamVolume(AudioManager.STREAM_MUSIC, 10, 0)

    @After
    fun done() {
        CallVolume.finishFade()
        CallVolume.cancelFade(); pass(0)
        // It keeps the volume of the first device it meets; each test has another one.
        CallVolume::class.java.getDeclaredField("fade").apply { isAccessible = true }.set(null, null)
    }

    private fun fade() = CallVolume.fadeOut(app, { playing }) { stopped++; playing = false }

    @Test
    fun `the sound goes down, the player stops, and the level is back`() {
        fade()
        val seen = mutableListOf<Int>()
        repeat(100) { pass(50); seen += level }
        assertTrue("$seen", seen.min() < 5)
        assertEquals(1, stopped)
        assertEquals(10, level)
    }

    @Test
    fun `while it fades the owner's level is the one from before`() {
        fade()
        repeat(100) { if (level == 10) pass(20) }
        assertTrue(level < 10)
        assertEquals(10, CallVolume.musicIndex(audio))
    }

    @Test
    fun `music that plays on is not stopped and gets its level back`() {
        fade()
        repeat(100) { if (level == 10) pass(20) }
        CallVolume.cancelFade()
        pass(5_000)
        assertEquals(0, stopped)
        assertEquals(10, level)
    }
}
