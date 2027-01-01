package io.github.muserooms.phone.sound

import android.app.Application
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import io.github.muserooms.audio.CallVolume
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** How loud the caller is, and that the music's own volume is not touched by it. */
@RunWith(RobolectricTestRunner::class)
class CallLoudnessTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val audio = app.getSystemService(AudioManager::class.java)
    private val top = CallVolume.top(audio)
    private val loudness = CallLoudness(app)
    private val music get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    @Before
    fun usual() {
        // One for the whole app: another test may have left its music fading out or muted.
        CallVolume.finishFade()
        CallVolume.mutedForPhone = false
        CallVolume.callLevel = null
        app.getSharedPreferences("phone_call_volume", Application.MODE_PRIVATE).edit().clear().commit()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 6, 0)
    }

    @After
    fun over() = loudness.end()

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    @Test
    fun `a call starts as loud as Muse, and the keys move the caller only`() {
        loudness.begin()
        assertEquals(6, CallVolume.callLevel)
        loudness.step(up = true)
        assertEquals(7f / top, loudness.level, 0.001f)
        assertEquals(6, music)
        loudness.end()
        assertNull(CallVolume.callLevel)
        assertEquals("Muse's again", 6f / top, loudness.level, 0.001f)
    }

    @Test
    fun `the caller is never silent, nor louder than the top`() {
        loudness.begin()
        repeat(30) { loudness.step(up = false) }
        assertEquals(1, CallVolume.callLevel)
        repeat(30) { loudness.step(up = true) }
        assertEquals(top, CallVolume.callLevel)
    }

    @Test
    fun `without a call the keys are not the caller's`() {
        loudness.step(up = true)
        assertNull(CallVolume.callLevel)
    }

    /** Music turned down for the evening must not make the next caller hard to hear. */
    @Test
    fun `the next call is as loud as the last one, whatever the music is at`() {
        loudness.begin()
        repeat(3) { loudness.step(up = true) }
        loudness.end()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 2, 0)
        CallLoudness(app).run {
            begin()
            assertEquals(9, CallVolume.callLevel)
            end()
        }
        assertEquals(2, music)
    }

    /** What the phone does to Android's call volume, as Android tells it. */
    private fun phoneSets(index: Int) {
        audio.setStreamVolume(voice, index, 0)
        app.sendBroadcast(Intent("android.media.VOLUME_CHANGED_ACTION").putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", voice))
        pass(0)
    }

    private val voice = AudioManager.STREAM_VOICE_CALL

    @Test
    fun `what the phone sets in the middle of a call is put right`() {
        loudness.begin()
        pass(5_000)
        val ours = audio.getStreamVolume(voice)
        phoneSets(1)
        pass(2_000)
        assertEquals(ours, audio.getStreamVolume(voice))
        assertEquals("the level is the owner's", 6, CallVolume.callLevel)
    }

    @Test
    fun `a phone that insists is left alone after a while, until a key is pressed`() {
        loudness.begin()
        pass(5_000)
        val ours = audio.getStreamVolume(voice)
        repeat(30) { phoneSets(1); pass(1_000) }
        assertEquals(1, audio.getStreamVolume(voice))
        loudness.step(up = true)
        pass(1_000)
        phoneSets(1)
        pass(1_000)
        assertTrue(audio.getStreamVolume(voice) >= ours)
    }

    @Test
    fun `after the call the phone's changes are not put back`() {
        loudness.begin()
        pass(5_000)
        loudness.end()
        pass(1_000)
        phoneSets(1)
        pass(2_000)
        assertEquals(1, audio.getStreamVolume(voice))
    }

    /** Android's Bluetooth sets it to what the phone last had, just after the answer. */
    @Test
    fun `what the phone sets just after the answer is put right`() {
        loudness.begin()
        pass(500)
        val ours = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
        audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, 1, 0)
        pass(2_000)
        assertEquals(ours, audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL))
    }
}
