package io.github.muserooms.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.phone.CallOut
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.widget.WidgetControls
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/**
 * What lies over what, tried with the eye and a finger: a button counts only if its colour is on the screen and a touch
 * at its place gets to it. Where its layer is missing or covered, nobody can answer.
 */
@RunWith(WholeApp::class)
class LayersOnScreenTest {
    @get:Rule val disk = TemporaryFolder()
    init { placeForTheApp() }

    private val running = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity = running.get()
    private val screen = OnScreen.of(activity)
    private val samples = PreviewSamples.of(Locale.JAPANESE)
    private val person = samples.people.first()

    @After
    fun close() {
        CallOut.card.value?.answer(false)
        SpaceControls.close()
        WidgetControls.hideShown()
        WidgetControls.attachDirForTest(null)
        MuseRoomsRuntime.setResting(false)
        MuseRoomsRuntime.attachStoreForTest(null, null, MuseRoomsUiState())
        show("reset")
        running.pause().stop().destroy()
    }

    private fun show(mode: String) { MuseRoomsRuntime.applyUiPreview(mode); screen.pass(1_500) }
    private fun home() { show("standby"); closed("あとで"); show("clock"); closed("はじめる"); screen.pass(1_500) }
    private fun closed(button: String) { if (button in screen.texts()) screen.tap(button) }
    private fun views(v: View = screen.root): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { views(g.getChildAt(it)) } }.orEmpty())
    private fun ask(): Job = CoroutineScope(Dispatchers.Main).launch { CallOut.sample(samples) }.also { screen.pass(1_500) }

    /** A finger on the middle of what reads [text]. */
    private fun touch(text: String) {
        val at = views().single { it.isShown && (it.contentDescription == text || (it as? TextView)?.text?.toString() == text) && it.isClickable }
        val where = IntArray(2).also(at::getLocationOnScreen)
        val x = where[0] + at.width * at.scaleX / 2
        val y = where[1] + at.height * at.scaleY / 2
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) activity.dispatchTouchEvent(MotionEvent.obtain(now, now + 50, action, x, y, 0))
        screen.pass(1_500)
    }

    /** The button to call is as green as it is made, beside its picture. */
    private fun green(text: String): Boolean {
        val at = views().single { it.isShown && it.contentDescription == text && it.isClickable }
        val where = IntArray(2).also(at::getLocationOnScreen)
        val seen = Bitmap.createBitmap(screen.root.width, screen.root.height, Bitmap.Config.ARGB_8888).also { screen.root.draw(Canvas(it)) }
            .getPixel(where[0] + at.width / 2, where[1] + at.height / 8)
        return Color.green(seen) > 180 && Color.red(seen) < 80 && Color.blue(seen) < 120
    }

    private fun widget(name: String) {
        File(disk.root, name).apply { mkdirs() }.let { File(it, "index.html").writeText(name) }
        WidgetControls.attachDirForTest(disk.root)
    }
    private fun widgetShows() = views().any { it is WebView && it.isShown }

    /** Everywhere Muse can be asked to call someone. */
    private val talks = listOf("listening", "thinking", "speaking", "conversation", "side_chat", "countdown", "video_call")

    @Test
    fun `whether to call someone can be answered in every conversation`() {
        for (mode in talks) for (button in listOf(R.string.dialog_call_out_call, R.string.dialog_cancel)) {
            home(); show(mode)
            val asked = ask()
            assertTrue("$mode: ${screen.texts()}", person in screen.texts())
            assertTrue("$mode: nothing lies over it", green(activity.getString(R.string.dialog_call_out_call)))
            touch(activity.getString(button))
            screen.until { asked.isCompleted }
            assertNull(mode, CallOut.card.value)
            assertFalse("$mode: gone after", person in screen.texts())
            show("reset")
        }
    }

    @Test
    fun `the conversation comes back after a no`() {
        for (mode in listOf("conversation", "video_call")) {
            home(); show(mode)
            val hangUp = activity.getString(R.string.call_hangup)
            assertTrue(mode, hangsUp(hangUp))
            val asked = ask()
            assertFalse("$mode: one way out at a time", hangsUp(hangUp))
            touch(activity.getString(R.string.dialog_cancel))
            screen.until { asked.isCompleted }
            screen.pass(1_500)
            assertTrue(mode, hangsUp(hangUp))
            show("reset")
        }
    }
    private fun hangsUp(name: String) = views().any { it.isShown && it.contentDescription == name }

    @Test
    fun `the question comes over a widget, with video and without`() {
        widget("memo")
        for (mode in listOf("conversation", "video_call")) {
            home(); show(mode)
            WidgetControls.showFor("memo", 60); screen.pass(1_500)
            assertTrue(mode, widgetShows())
            val asked = ask()
            touch(activity.getString(R.string.dialog_call_out_call))
            screen.until { asked.isCompleted }
            WidgetControls.hideShown(); show("reset")
        }
    }

    @Test
    fun `a touch on a widget in a conversation with video puts it away`() {
        widget("memo")
        home(); show("video_call")
        WidgetControls.showFor("memo", 60); screen.pass(1_500)
        val page = views().single { it is WebView && it.isShown }
        val where = IntArray(2).also(page::getLocationOnScreen)
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP))
            activity.dispatchTouchEvent(MotionEvent.obtain(now, now + 50, action, where[0] + page.width / 2f, where[1] + page.height / 2f, 0))
        screen.pass(1_500)
        assertFalse(widgetShows())
    }

    @Test
    fun `the question comes over a web page and wakes a screen at rest`() {
        home()
        SpaceControls.show(); screen.pass(1_500)
        var asked = ask()
        assertNull("the page goes", SpaceControls.open.value)
        touch(activity.getString(R.string.dialog_call_out_call))
        screen.until { asked.isCompleted }
        MuseRoomsRuntime.setResting(true); screen.pass(1_500)
        asked = ask()
        touch(activity.getString(R.string.dialog_call_out_call))
        screen.until { asked.isCompleted }
        assertEquals(null, CallOut.card.value)
    }
}
