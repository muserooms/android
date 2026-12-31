package io.github.muserooms.ui.browser

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.ui.OnScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The browser's pages and popups, with web views that load nothing. */
@RunWith(RobolectricTestRunner::class)
class WebPagesTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val place = FrameLayout(screen.activity).also { screen.show(it) }
    private val crashes = mutableListOf<String?>()
    private var percent = -1
    private var full: View? = null
    private val pages = WebPages(screen.activity, place, object : WebPages.Host {
        override fun pageChanged() = Unit
        override fun loaded(percent: Int) { this@WebPagesTest.percent = percent }
        override fun showFull(view: View, done: WebChromeClient.CustomViewCallback) { full = view }
        override fun leaveFull() { full = null }
        override fun crashed(url: String?) { crashes += url }
    })

    @After
    fun done() = scope.cancel()

    private fun views() = List(place.childCount) { place.getChildAt(it) as WebView }
    private val top get() = views().last()
    private val WebView.client get() = shadowOf(this).webViewClient
    private val WebView.chrome get() = shadowOf(this).webChromeClient!!
    private fun gone(view: WebView) = view.client.onRenderProcessGone(view, object : RenderProcessGoneDetail() {
        override fun didCrash() = true
        override fun rendererPriorityAtExit() = 0
    })

    private fun request(url: String, main: Boolean = true) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = main
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }
    /** True when the page may not go there by itself. */
    private fun held(url: String, main: Boolean = true) = top.client.shouldOverrideUrlLoading(top, request(url, main))

    private fun popup(byPerson: Boolean): Boolean {
        val told = Message.obtain(Handler(Looper.getMainLooper())).also { it.obj = top.WebViewTransport() }
        return top.chrome.onCreateWindow(top, false, byPerson, told)
    }

    @Test
    fun `a popup lies over its page, and opening an address closes it`() {
        pages.open("https://a.example/")
        assertTrue(popup(byPerson = true))
        assertEquals(2, views().size)
        val popup = top
        pages.open("https://b.example/")
        assertEquals("https://b.example/", shadowOf(views().single()).lastLoadedUrl)
        assertTrue(shadowOf(popup).wasDestroyCalled())
    }

    @Test
    fun `a page cannot fill the memory with popups, and a person's makes room`() {
        pages.open("https://a.example/")
        repeat(3) { assertTrue(popup(byPerson = false)) }
        assertFalse(popup(byPerson = false))
        val (page, oldest) = views()
        assertTrue(popup(byPerson = true))
        assertEquals(4, views().size)
        assertTrue("the page itself stays", views()[0] === page)
        assertFalse(oldest in views())
    }

    @Test
    fun `back closes a popup, and does nothing at the first page`() {
        pages.open("https://a.example/")
        popup(byPerson = true)
        assertTrue(pages.back())
        assertEquals(1, views().size)
        assertFalse(pages.back())
    }

    @Test
    fun `only a popup can close itself`() {
        pages.open("https://a.example/")
        top.chrome.onCloseWindow(top)
        assertEquals(1, views().size)
        popup(byPerson = true)
        top.chrome.onCloseWindow(top)
        assertEquals(1, views().size)
    }

    @Test
    fun `links to apps do nothing, and pages go over https`() {
        pages.open("https://a.example/")
        assertTrue(held("intent://scan/#Intent;end")); assertTrue(held("market://details?id=x"))
        assertFalse(held("https://b.example/"))
        assertEquals("https://a.example/", shadowOf(top).lastLoadedUrl)
        assertTrue(held("http://b.example/"))
        assertEquals("https://b.example/", shadowOf(top).lastLoadedUrl)
        assertFalse("a frame in the page", held("http://c.example/", main = false))
    }

    @Test
    fun `a site that sends https back to http does not go round for ever`() {
        pages.open("https://a.example/")
        assertTrue(held("http://b.example/"))
        assertFalse(held("http://b.example/"))
        screen.pass(11_000)
        assertTrue("later it is tried again", held("http://b.example/"))
    }

    @Test
    fun `after a crash all are gone, and the page opens again once`() {
        pages.open("https://a.example/")
        popup(byPerson = true)
        full = View(screen.activity)
        val (page, popup) = views()
        assertTrue("without this Android stops the app", gone(popup)); gone(page)
        assertTrue(pages.isEmpty)
        assertNull(full)
        assertEquals("told once", listOf<String?>("https://a.example/"), crashes)
        pages.open("https://a.example/")
        gone(top)
        assertEquals("twice in a minute: not again", listOf("https://a.example/", null), crashes)
        screen.pass(61_000)
        pages.open("https://a.example/")
        gone(top)
        assertEquals("https://a.example/", crashes.last())
    }

    /** Muse would wait for the answer for ever. */
    @Test
    fun `a script that waits when the page crashes gets no answer, but an end`() {
        pages.open("https://a.example/")
        val answers = mutableListOf<String?>()
        scope.launch { answers += pages.eval("1 + 1") }
        screen.settle()
        assertTrue(answers.isEmpty())
        gone(top)
        screen.settle()
        assertEquals(listOf<String?>(null), answers)
        scope.launch { answers += pages.eval("1 + 1") }
        screen.settle()
        assertEquals("with no page at all", 2, answers.size)
    }

    @Test
    fun `it waits for the page to load, but not for ever`() {
        pages.open("https://a.example/")
        top.client.onPageStarted(top, "https://a.example/", null)
        var settled = 0
        scope.launch { pages.settle(5_000) { true }; settled++ }
        screen.pass(2_000)
        assertEquals(0, settled)
        top.client.onPageFinished(top, "https://a.example/")
        screen.pass(200)
        assertEquals(1, settled)
        top.client.onPageStarted(top, "https://a.example/b", null)
        scope.launch { pages.settle(5_000) { true }; settled++ }
        screen.pass(6_000)
        assertEquals(2, settled)
    }

    @Test
    fun `a page behind a popup does not move the bar`() {
        pages.open("https://a.example/")
        val page = top
        popup(byPerson = true)
        top.chrome.onProgressChanged(top, 40)
        page.chrome.onProgressChanged(page, 90)
        assertEquals(40, percent)
    }

    @Test
    fun `no page gets the camera or the microphone`() {
        pages.open("https://a.example/")
        var denied = false
        top.chrome.onPermissionRequest(object : PermissionRequest() {
            override fun getOrigin(): Uri = Uri.parse("https://a.example/")
            override fun getResources() = arrayOf(RESOURCE_AUDIO_CAPTURE)
            override fun grant(resources: Array<out String>?) = error("granted")
            override fun deny() { denied = true }
        })
        assertTrue(denied)
    }

    @Test
    fun `closed, nothing is left`() {
        pages.open("https://a.example/")
        popup(byPerson = true)
        pages.free()
        assertEquals(0, place.childCount)
        assertTrue(pages.isEmpty)
        assertNull(pages.url)
    }
}
