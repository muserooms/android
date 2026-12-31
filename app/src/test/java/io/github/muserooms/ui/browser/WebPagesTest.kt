package io.github.muserooms.ui.browser

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.ui.OnScreen
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    private val sites = mutableListOf<String>()
    private var reply: (Boolean) -> Unit = {}
    private var asking: Job? = null
    private val questions = mutableListOf<PageQuestion>()
    private var dropped = 0
    private var cannotAsk = false
    private var full: View? = null
    private val pages = WebPages(screen.activity, place, object : WebPages.Host {
        override fun pageChanged() = Unit
        override fun loaded(percent: Int) { this@WebPagesTest.percent = percent }
        override fun showFull(view: View, done: WebChromeClient.CustomViewCallback) { full = view }
        override fun leaveFull() { full = null }
        override fun crashed(url: String?) { crashes += url }
        override fun askToPlay(site: String, answer: (Boolean) -> Unit): Job { sites += site; reply = answer; return Job().also { asking = it } }
        override fun ask(question: PageQuestion): (() -> Unit)? { questions += question; return if (cannotAsk) null else ({ dropped++; question.answer(null) }) }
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

    private class Wish(private val from: String, private vararg val wants: String) : PermissionRequest() {
        var granted: List<String>? = null
        var denied = false
        override fun getOrigin(): Uri = Uri.parse(from)
        override fun getResources() = arrayOf(*wants)
        override fun grant(resources: Array<out String>) { check(!denied && granted == null); granted = resources.toList() }
        override fun deny() { check(granted == null); denied = true }
    }

    @Test
    fun `a protected video plays only after a yes, and nothing else comes with it`() {
        pages.open("https://a.example/")
        val video = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
        val yes = Wish("https://a.example/", video, PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        top.chrome.onPermissionRequest(yes)
        assertEquals(listOf("a.example"), sites)
        assertTrue("it waits", yes.granted == null && !yes.denied)
        reply(true)
        assertEquals("not the camera", listOf(video), yes.granted)
        val no = Wish("https://a.example/", video)
        top.chrome.onPermissionRequest(no); reply(false)
        assertTrue(no.denied)
        // Anyone on the way could stand in for a site without https.
        val plain = Wish("http://a.example/", video)
        top.chrome.onPermissionRequest(plain)
        assertTrue(plain.denied)
        assertEquals(2, sites.size)
    }

    @Test
    fun `the question goes with the page that asked`() {
        pages.open("https://a.example/")
        val wish = Wish("https://a.example/", PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)
        top.chrome.onPermissionRequest(wish)
        top.chrome.onPermissionRequestCanceled(wish)
        assertTrue(asking!!.isCancelled)
        top.chrome.onPermissionRequest(Wish("https://a.example/", PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
        assertFalse(asking!!.isCancelled)
        pages.free()
        assertTrue(asking!!.isCancelled)
    }

    @Test
    fun `desktop pages are asked for by the page shown, the popups and the next page`() {
        pages.open("https://a.example/")
        val phone = top.settings.userAgentString
        popup(byPerson = true)
        pages.setDesktop(true)
        for (view in views()) {
            assertTrue(view.settings.userAgentString, "X11; Linux x86_64" in view.settings.userAgentString && view.settings.useWideViewPort)
        }
        pages.setDesktop(false)
        assertEquals(phone, top.settings.userAgentString)
        assertFalse(top.settings.useWideViewPort)
    }

    @Test
    fun `the user agent of a computer has nothing of the device`() {
        val device = "Mozilla/5.0 (Linux; Android 11; Echo Show 5 (2nd Generation) Build/X; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/146.0.0.0 Mobile Safari/537.36"
        val phone = SiteIdentity.plainChrome(device)
        assertEquals("Mozilla/5.0 (Linux; Android 11; Echo Show 5 (2nd Generation) Build/X) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Mobile Safari/537.36", phone)
        assertEquals("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36", SiteIdentity.computer(phone))
    }

    /** A page's question as Android hands it over, with the answer it got. */
    private class Asked {
        var ready = 0
        val result: JsPromptResult = JsPromptResult::class.java.constructors.single { it.parameterCount == 1 }.let { c ->
            c.newInstance(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(c.parameterTypes.single())) { _, _, _ -> ready++; null }) as JsPromptResult
        }
        /** Robolectric keeps a cancel to itself. */
        val no get() = shadowOf(result as JsResult).wasCancelled()
        val yes get() = JsResult::class.java.getMethod("getResult").invoke(result) as Boolean
        val text get() = JsPromptResult::class.java.getMethod("getStringResult").invoke(result) as String?
    }

    @Test
    fun `a page's question gets one answer`() {
        pages.open("https://a.example/")
        val prompt = Asked()
        assertTrue(top.chrome.onJsPrompt(top, "https://a.example/x", "Your name?", "Muse", prompt.result))
        val question = questions.single()
        assertEquals(listOf("a.example", "Your name?", "Muse"), listOf(question.site, question.message, question.preset))
        question.answer("Echo"); question.answer(null)
        assertEquals(listOf(1, true, "Echo", false), listOf(prompt.ready, prompt.yes, prompt.text, prompt.no))
        val confirm = Asked()
        top.chrome.onJsConfirm(top, "https://a.example/", "Sure?", confirm.result)
        questions.last().answer(null)
        assertTrue(confirm.no && !confirm.yes)
        pages.dropQuestions()
        assertEquals("nothing left to take away", 0, dropped)
    }

    @Test
    fun `a page's question goes with the page, and one that cannot be shown is a no`() {
        pages.open("https://a.example/")
        popup(byPerson = true)
        val gone = Asked()
        top.chrome.onJsAlert(top, "https://b.example/", "Hello", gone.result)
        assertTrue(pages.back())
        assertEquals(1, dropped)
        assertTrue(gone.no)
        cannotAsk = true
        val unseen = Asked()
        top.chrome.onJsBeforeUnload(top, "https://a.example/", "", unseen.result)
        assertTrue("the page does not wait for ever", unseen.no)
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
