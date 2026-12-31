package io.github.muserooms.ui.browser

import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.EditText
import io.github.muserooms.room.BrowserControls
import io.github.muserooms.ui.OnScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The browser's bar and pages together; what a site really does is looked at on the device. */
@RunWith(RobolectricTestRunner::class)
class MuseWebPanelTest {
    private val screen = OnScreen()
    private var closed = 0
    private val panel = MuseWebPanel(screen.activity, screen.geo) { closed++ }.also { screen.show(it) }
    private val address get() = all(panel).filterIsInstance<EditText>().single()
    private val pages get() = all(panel).filterIsInstance<WebView>()

    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } }.orEmpty())

    @After
    fun done() {
        panel.release()
        BrowserControls.reset()
    }

    private fun open(url: String = "https://example.com/news") { panel.open(url); screen.settle() }
    private fun type(text: String) {
        address.performClick()
        address.setText(text)
        address.onEditorAction(EditorInfo.IME_ACTION_GO)
        screen.settle()
    }

    @Test
    fun `the bar tells the site, not the whole address`() {
        open()
        assertEquals("example.com", address.text.toString())
        assertEquals("https://example.com/news", shadowOf(pages.single()).lastLoadedUrl)
    }

    @Test
    fun `an address typed opens in the same page`() {
        open()
        type("example.org/a")
        assertEquals("https://example.org/a", shadowOf(pages.single()).lastLoadedUrl)
        assertFalse(address.hasFocus())
    }

    @Test
    fun `back leaves typing first, and at the first page says there is nothing more`() {
        open()
        address.performClick()
        assertTrue(address.hasFocus())
        assertTrue(panel.back())
        assertFalse(address.hasFocus())
        assertFalse(panel.back())
    }

    @Test
    fun `a video's full screen covers everything until back`() {
        open()
        val video = View(screen.activity)
        var told = false
        val chrome = shadowOf(pages.single()).webChromeClient
        chrome.onShowCustomView(video, WebChromeClient.CustomViewCallback { told = true })
        assertEquals(panel, video.parent)
        assertTrue(panel.back())
        assertEquals(null, video.parent)
        assertTrue("the page knows", told)
    }

    @Test
    fun `while Muse works the page, the bar says so and back takes over`() {
        open()
        BrowserControls.handToMuse()
        panel.setMuseWorking(true)
        assertTrue(address.text.toString(), address.text.toString() != "example.com" && "example.com" in address.text)
        assertTrue(panel.back())
        assertFalse(BrowserControls.allowed.value)
        panel.setMuseWorking(false)
        assertEquals("example.com", address.text.toString())
    }

    @Test
    fun `closing keeps the page for the fade, and frees it after`() {
        open()
        panel.release(fadeMs = 420L)
        assertFalse(panel.isOpen)
        assertEquals(1, pages.size)
        screen.pass(500)
        assertEquals(0, pages.size)
    }

    @Test
    fun `opened again during the fade, the page stays`() {
        open()
        panel.release(fadeMs = 420L)
        open("https://example.org/")
        screen.pass(500)
        assertEquals("https://example.org/", shadowOf(pages.single()).lastLoadedUrl)
    }

    @Test
    fun `the close button asks to close`() {
        open()
        screen.tap("閉じる")
        assertEquals(1, closed)
    }
}
