package io.github.muserooms.ui.browser

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.EditText
import io.github.muserooms.R
import io.github.muserooms.room.BrowserControls
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import io.github.muserooms.ui.settings.MuseCards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowJsPromptResult

/** The browser's bar and pages together; what a site really does is looked at on the device. */
@OptIn(ExperimentalCoroutinesApi::class)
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
    fun `a page's question goes as soon as the browser closes, and none comes after`() {
        val dialogs = PageDialogs(screen.activity, MuseCards(screen.activity, screen.geo.scale) {})
        val asking = MuseWebPanel(screen.activity, screen.geo, askForPage = dialogs::ask) {}.also { screen.root.addView(it); it.open("https://example.org/") }
        val page = all(asking).filterIsInstance<WebView>().single()
        fun alert(): JsResult = ShadowJsPromptResult.newInstance().also { shadowOf(page).webChromeClient!!.onJsAlert(page, "https://example.org/", "Hello", it) }
        val first = alert()
        screen.settle()
        assertTrue("Hello" in screen.texts())
        asking.release(fadeMs = 420L)
        assertTrue(shadowOf(first).wasCancelled())
        assertNull(screen.dialog)
        assertTrue("while it fades out", shadowOf(alert()).wasCancelled())
        assertNull(screen.dialog)
        screen.pass(500)
        screen.root.removeView(asking)
    }

    @Test
    fun `the desktop switch reloads the page and stays as it was left`() {
        open()
        panel.looksLike("browser-bar")
        val name = screen.activity.getString(R.string.browser_desktop)
        screen.tap(name)
        assertTrue("X11" in pages.single().settings.userAgentString)
        panel.looksLike("browser-desktop")
        val next = MuseWebPanel(screen.activity, screen.geo) {}.also { screen.root.addView(it); it.open("https://example.org/") }
        assertTrue("X11" in all(next).filterIsInstance<WebView>().single().settings.userAgentString)
        next.release()
        screen.root.removeView(next)
        screen.tap(name)
        assertFalse("X11" in pages.single().settings.userAgentString)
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
    fun `the switch gives the page to Muse and takes it back`() {
        open()
        assertTrue("on when it opens", BrowserControls.allowed.value)
        screen.tap("Museに任せる")
        assertFalse(BrowserControls.allowed.value)
        screen.tap("Museに任せる")
        assertTrue(BrowserControls.allowed.value)
    }

    /** Muse reads the page and steps back through the same panel; each counts as use, so the browser stays open. */
    @Test
    fun `Muse's hands work the page that is open, and only then`() {
        var used = 0
        val hands = PageBridge(panel) { used++ }
        val scope = CoroutineScope(Dispatchers.Main)
        assertNull("no page", scope.async { hands.eval("1") }.also { screen.settle() }.getCompleted())
        open()
        val asked = scope.async { hands.eval("document.title") }
        screen.settle()
        val page = shadowOf(pages.single())
        assertEquals("document.title", page.lastEvaluatedJavascript)
        page.lastEvaluatedJavascriptCallback.onReceiveValue("news")
        screen.settle()
        assertEquals("news", asked.getCompleted())
        assertFalse("the first page", scope.async { hands.back() }.also { screen.settle() }.getCompleted())
        val rest = scope.async { hands.settle(1_000) }
        screen.pass(3_000)
        assertTrue(rest.isCompleted)
        assertEquals(3, used)
        scope.cancel()
    }

    @Test
    fun `a line under the bar shows how far the page is`() {
        open()
        fun line() = all(panel).filter { it.isShown && it.layoutParams.height == screen.geo.px(2) }
        val chrome = shadowOf(pages.single()).webChromeClient
        chrome.onProgressChanged(pages.single(), 50); screen.settle()
        assertEquals(screen.geo.widthPx / 2, line().single().layoutParams.width)
        chrome.onProgressChanged(pages.single(), 100); screen.settle()
        assertTrue(line().isEmpty())
    }

    @Test
    fun `a page whose renderer is gone opens again`() {
        open()
        val old = pages.single()
        shadowOf(old).webViewClient.onRenderProcessGone(old, object : RenderProcessGoneDetail() {
            override fun didCrash() = true
            override fun rendererPriorityAtExit() = 0
        })
        screen.pass(5_000)
        assertNotSame(old, pages.single())
        assertEquals("https://example.com/news", shadowOf(pages.single()).lastLoadedUrl)
    }

    @Test
    fun `back on the keyboard leaves typing`() {
        open()
        address.performClick()
        address.onKeyPreIme(KeyEvent.KEYCODE_BACK, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        assertFalse(address.hasFocus())
        assertEquals("example.com", address.text.toString())
    }

    @Test
    fun `the close button asks to close`() {
        open()
        screen.tap("閉じる")
        assertEquals(1, closed)
    }
}
