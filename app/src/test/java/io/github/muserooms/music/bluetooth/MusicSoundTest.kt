package io.github.muserooms.music.bluetooth

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Whether the phone's music sounds, told from Android's list of what plays, which names no app. */
@RunWith(RobolectricTestRunner::class)
class MusicSoundTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val audio = shadowOf(app.getSystemService(AudioManager::class.java))
    private var changes = 0

    private fun made() = MusicSound(app, Handler(Looper.getMainLooper())) { changes++ }

    private fun kind(usage: Int, content: Int = AudioAttributes.CONTENT_TYPE_UNKNOWN) = AudioAttributes.Builder().setUsage(usage).setContentType(content).build()
    private val phones = kind(AudioAttributes.USAGE_MEDIA)
    private val ours = listOf(kind(AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.CONTENT_TYPE_SPEECH),
        kind(AudioAttributes.USAGE_MEDIA, AudioAttributes.CONTENT_TYPE_MUSIC))

    private fun plays(kinds: List<AudioAttributes>) {
        audio.setActivePlaybackConfigurationsFor(kinds, true)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A device may not list it at all. */
    @Test
    fun `until the music was once in the list, silence there means nothing`() {
        val sound = made()
        assertNull(sound.streaming)
        plays(ours)
        assertNull("the app's own sounds are not the phone's music", sound.streaming)
        assertEquals(0, changes)
        plays(ours + phones)
        assertEquals(true, sound.streaming)
        plays(ours)
        assertEquals(false, sound.streaming)
        assertEquals("told at each change, and only then", 2, changes)
    }

    @Test
    fun `that the device lists it is known at the next start too`() {
        made()
        plays(listOf(phones))
        plays(emptyList())
        assertEquals(false, made().streaming)
    }

    @Test
    fun `music that plays already at the start is seen`() {
        audio.setActivePlaybackConfigurationsFor(listOf(phones))
        assertEquals(true, made().streaming)
    }
}
