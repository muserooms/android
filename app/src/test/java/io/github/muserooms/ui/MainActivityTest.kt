package io.github.muserooms.ui

import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import io.github.muserooms.R
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.music.Music
import io.github.muserooms.room.SpaceControls
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.CallPhase
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/**
 * The whole app on the computer, from its start to its end, with the samples for screenshots in place of Muse and the
 * phone: that its parts are put together and follow the state. What each part does is tested on its own.
 */
@RunWith(WholeApp::class)
class MainActivityTest {
    init { placeForTheApp() }

    private val running = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity = running.get()
    private val screen = OnScreen.of(activity)
    private val samples = PreviewSamples.of(Locale.JAPANESE)
    private val state get() = MuseRoomsRuntime.state.value

    /** The app goes on in the next test, as it does without its screen. */
    @After
    fun close() {
        SpaceControls.close()
        MuseRoomsRuntime.setResting(false)
        show("reset")
        running.pause().stop().destroy()
    }

    private fun show(vararg modes: String) { for (mode in modes) { MuseRoomsRuntime.applyUiPreview(mode); screen.pass(1_500) } }
    private fun has(text: String) = screen.texts().any { text in it }
    private fun assertShows(text: String) = assertTrue("$text in ${screen.texts()}", has(text))

    /** The home screen of a set up Echo Show, at a time of the samples. */
    private fun home() { show("standby"); if (has("あとで")) screen.tap("あとで"); show("clock"); if (has("はじめる")) screen.tap("はじめる"); screen.pass(1_500) }

    private fun key(code: Int, heldMs: Long = 100) {
        val at = SystemClock.uptimeMillis()
        activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0))
        activity.dispatchKeyEvent(KeyEvent(at, at + heldMs, KeyEvent.ACTION_UP, code, 0))
        screen.pass(1_000)
    }

    @Suppress("DEPRECATION")
    private fun back() { activity.onBackPressed(); screen.pass(1_000) }

    @Test
    fun `a new Echo Show starts with the setup`() {
        screen.pass(1_000)
        assertShows("SDKトークンを登録")
        assertFalse(state.isPaired)
    }

    @Test
    fun `the home screen shows the time, and its mark opens the settings`() {
        home()
        assertShows("10:08")
        screen.tap("設定")
        assertShows("自動終了（無音時）")
        back()
        assertFalse(has("自動終了（無音時）"))
        assertShows("10:08")
    }

    @Test
    fun `a conversation takes the place of the clock, and back ends it`() {
        home()
        show("conversation")
        assertShows(samples.answer)
        assertFalse(has("10:08"))
        show("side_chat")
        assertShows(samples.chat)
        back()
        assertEquals(CallPhase.IDLE, state.callPhase)
        assertShows("10:08")
    }

    /** Else nobody could see who calls, answer or hang up. */
    @Test
    fun `a call of the phone comes over the settings and a web page`() {
        home()
        screen.tap("設定")
        show("phone_ringing")
        assertShows(samples.people.first())
        assertFalse(has("自動終了（無音時）"))
        show("reset"); home()
        SpaceControls.show(); screen.pass(1_000)
        show("phone_ringing")
        assertNull(SpaceControls.open.value)
        assertShows(samples.people.first())
    }

    @Test
    fun `Muse calls, rests or is away, and the screen tells`() {
        home()
        show("muse_calling")
        assertShows(samples.topic)
        show("reset"); home()
        show("suspended")
        val asleep = screen.texts()
        show("unsuspended")
        assertTrue(asleep.toString(), asleep != screen.texts())
        show("call_failed")
        assertTrue("its card is up", screen.dialog != null)
    }

    /** The touch that wakes it must not open anything. */
    @Test
    fun `the top button rests the screen, and a touch only wakes it`() {
        home()
        key(KeyEvent.KEYCODE_F12)
        assertTrue(state.resting)
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val touch = MotionEvent.obtain(0, SystemClock.uptimeMillis(), action, 56f, 52f, 0)
            assertTrue(activity.dispatchTouchEvent(touch))
        }
        screen.pass(1_000)
        assertFalse(state.resting)
        assertFalse("no settings", has("自動終了（無音時）"))
        key(KeyEvent.KEYCODE_F12, heldMs = 1_500)
        assertFalse("held long it is the microphone's", state.resting)
    }

    private fun touch(x: Float, action: Int, y: Float = 300f) {
        activity.dispatchTouchEvent(MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), action, x, y, 0))
    }
    private fun tapAt(x: Float) { touch(x, MotionEvent.ACTION_DOWN); touch(x, MotionEvent.ACTION_UP); screen.pass(1_500) }
    private fun swipe(from: Float, to: Float) {
        touch(from, MotionEvent.ACTION_DOWN)
        for (i in 1..10) { touch(from + (to - from) * i / 10, MotionEvent.ACTION_MOVE); screen.pass(20) }
        touch(to, MotionEvent.ACTION_UP); screen.pass(2_000)
    }

    @Test
    fun `a tap beside Muse or a swipe brings the talk card, and the next takes it away`() {
        val hint = activity.getString(R.string.talk_card_hint, "Muse")
        home()
        tapAt(820f)
        assertShows(hint)
        // Muse has moved over to the left: beside her is the middle now.
        tapAt(480f)
        assertFalse(has(hint))
        swipe(700f, 200f)
        assertShows(hint)
        swipe(200f, 700f)
        assertFalse(has(hint))
    }

    /** The samples have no link to Muse, so nothing can start. */
    @Test
    fun `a tap on Muse or the talk card starts nothing without a link`() {
        home()
        show("offline")
        tapAt(480f)
        assertEquals(CallPhase.IDLE, state.callPhase)
        tapAt(820f)
        screen.tap(activity.getString(R.string.talk_card_hint, "Muse"))
        screen.pass(1_000)
        assertEquals(CallPhase.IDLE, state.callPhase)
    }

    @Test
    fun `a web page takes the back key first, and an opened app stays as it is`() {
        home()
        SpaceControls.show(); screen.pass(1_000)
        assertTrue(SpaceControls.open.value != null)
        back(); back()
        assertNull(SpaceControls.open.value)
        running.newIntent(Intent())
        running.windowFocusChanged(true)
        screen.pass(500)
        assertShows("10:08")
    }

    /** What the pictures in the documents are taken of. */
    @Test
    fun `each sample shows what it stands for`() {
        home()
        // On a widget, which is a web page.
        show("pinned")
        assertTrue("朝のニュース" in state.pinnedNotice)
        show("unpin")
        assertEquals("", state.pinnedNotice)
        show("now_playing")
        assertEquals(samples.artist, Music.state.value.artist)
        show("clock")
        assertNull(Music.state.value.artist)
        show("streaming")
        screen.until { "おはようございます" in state.transcriptText }
        show("countdown")
        assertEquals(5, state.hangupSeconds)
        show("reset"); home()
        for (step in 1..4) { show("setup$step"); assertFalse("step $step", has("10:08")) }
        back()
        assertShows("10:08")
    }

    @Test
    fun `the volume keys change the volume`() {
        home()
        val audio = activity.getSystemService(AudioManager::class.java)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        key(KeyEvent.KEYCODE_VOLUME_UP)
        assertEquals(6, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        repeat(2) { key(KeyEvent.KEYCODE_VOLUME_DOWN) }
        assertEquals(4, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
    }
}
