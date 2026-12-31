package io.github.muserooms.ui.status

import android.content.Intent
import android.media.AudioManager
import android.view.ViewGroup
import io.github.muserooms.FakeControls
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The volume on the screen: for a moment after a key or a change from the phone, and for nothing else. */
@RunWith(RobolectricTestRunner::class)
class VolumeShownTest {
    private val screen = OnScreen()
    private val hud = VolumeHud(screen.activity).also { screen.show(it.view, w = VOLUME_HUD_W, h = 48) }
    private val keys = VolumeKeys(screen.activity, hud, FakeControls(homeState))
    private val audio = screen.activity.getSystemService(AudioManager::class.java)
    private val bar get() = (hud.view as ViewGroup).getChildAt(2).layoutParams.width
    private val shown get() = hud.view.alpha == 1f

    init {
        // One for the whole app: another test may have left its music fading out or muted.
        CallVolume.finishFade()
        CallVolume.mutedForPhone = false
        screen.pass(5_000)
    }

    @After fun done() = keys.stopListening()

    private fun volumeChanged(stream: Int) {
        screen.activity.sendBroadcast(Intent("android.media.VOLUME_CHANGED_ACTION").putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", stream))
        screen.pass(300)
    }

    @Test
    fun `it shows for a moment and goes by itself`() {
        assertEquals(0f, hud.view.alpha, 0f)
        hud.show(0.5f)
        screen.pass(300)
        assertTrue(shown)
        val half = bar
        screen.pass(1_000)
        hud.show(1f)
        screen.pass(1_000)
        assertTrue("each change gives it its time anew", shown)
        assertEquals(half * 2, bar)
        screen.pass(2_000)
        assertEquals(0f, hud.view.alpha, 0f)
    }

    @Test
    fun `a change of the music's volume from elsewhere is shown, one of another sound is not`() {
        keys.listen()
        volumeChanged(AudioManager.STREAM_ALARM)
        assertEquals(0f, hud.view.alpha, 0f)
        volumeChanged(AudioManager.STREAM_MUSIC)
        assertTrue(shown)
        screen.pass(3_000)
        keys.stopListening()
        volumeChanged(AudioManager.STREAM_MUSIC)
        assertEquals("nobody listens any more", 0f, hud.view.alpha, 0f)
    }

    @Test
    fun `the keys show the volume they set`() {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        keys.press(up = true)
        screen.pass(300)
        assertTrue(shown)
        val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        assertEquals(6, now)
        val louder = bar
        keys.press(up = false)
        screen.pass(300)
        assertEquals(5, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertTrue(bar < louder)
    }
}
