package io.github.muserooms.ui.standby

import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.widget.Widget
import io.github.muserooms.widget.WidgetHosts
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What a widget's page may load: its own files and the hosts the owner allowed, and nothing else. */
@RunWith(RobolectricTestRunner::class)
class WidgetPagesTest {
    @get:Rule val disk = TemporaryFolder()
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private var broken = 0
    private val gone = mutableListOf<WebView>()
    private val card = FrameLayout(screen.activity).also { screen.show(it) }
    private val image = ImageView(screen.activity)
    private val pages = WidgetPages(screen.activity, scope, 448, { gone += it }, { broken++ })
    private val hosts = WidgetHosts(listOf("api.example.com", "no.example.com"), allowed = setOf("api.example.com"), denied = setOf("no.example.com"))

    @After
    fun done() = scope.cancel()

    private fun zip(name: String = "weather"): Widget {
        val folder = File(disk.root, name).apply { mkdirs() }
        File(folder, "index.html").writeText("<!doctype html><html><head></head><body>sunny</body></html>")
        File(folder, "data.json").writeText("{\"c\": 21}")
        File(disk.root, "secret.txt").writeText("not for widgets")
        return Widget(name, File(folder, "index.html"), html = true, from = null, to = null, stamp = 1L, bundle = true, hosts = hosts)
    }

    private fun page(w: Widget): WebView = pages.bind(card, image, null, w)!!

    private fun request(url: String, main: Boolean) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = main
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }
    private fun WebView.ask(url: String, main: Boolean = false): WebResourceResponse? = shadowOf(this).webViewClient.shouldInterceptRequest(this, request(url, main))
    private fun WebResourceResponse.text() = data.bufferedReader().readText()

    @Test
    fun `a page gets its own files, with the policy for the hosts it may reach`() {
        val web = page(zip())
        val home = "https://${widgetHost("weather")}"
        assertEquals("$home/index.html", shadowOf(web).lastLoadedUrl)
        val index = web.ask("$home/index.html", main = true)!!
        assertEquals("text/html", index.mimeType)
        assertTrue("sunny" in index.text())
        val policy = index.responseHeaders.getValue("Content-Security-Policy")
        assertTrue(policy, "api.example.com" in policy && "no.example.com" !in policy)
        val data = web.ask("$home/data.json")!!
        assertEquals("application/json" to "no-store", data.mimeType to data.responseHeaders["Cache-Control"])
        assertEquals("{\"c\": 21}", data.text())
        assertEquals(404, web.ask("$home/gone.js")!!.statusCode)
    }

    @Test
    fun `it cannot climb out of its folder, or into another widget's`() {
        val web = page(zip())
        val out = web.ask("https://${widgetHost("weather")}/..%2Fsecret.txt")!!
        assertEquals(404, out.statusCode)
        assertEquals("", out.text())
        zip("memo")
        assertEquals(403, web.ask("https://${widgetHost("memo")}/index.html")!!.statusCode)
    }

    @Test
    fun `only the allowed hosts are reached`() {
        val web = page(zip())
        assertNull("left to go out", web.ask("https://api.example.com/v1"))
        for (url in listOf("https://no.example.com/", "https://other.example.com/", "http://192.0.2.1/", "https://api.example.com.evil.example/"))
            assertEquals(url, 403, web.ask(url)!!.statusCode)
        assertTrue("no page leads away", shadowOf(web).webViewClient.shouldOverrideUrlLoading(web, request("https://api.example.com/", true)))
    }

    @Test
    fun `a page of one file has no files to ask for`() {
        val file = disk.newFile("clock.html").apply { writeText("<html><body>10:09</body></html>") }
        val web = page(Widget("clock", file, html = true, from = null, to = null, stamp = 1L))
        assertNull("the page itself", web.ask("data:text/html,x", main = true))
        assertEquals(403, web.ask("https://${widgetHost("clock")}/index.html")!!.statusCode)
        assertTrue("10:09" in shadowOf(web).lastLoadDataWithBaseURL.data)
        with(web.settings) { assertFalse(allowFileAccess || allowContentAccess) }
    }

    @Test
    fun `a page that cannot load shows nothing, and is told`() {
        val web = page(zip())
        val client = shadowOf(web).webViewClient
        client.onReceivedHttpError(web, request("https://${widgetHost("weather")}/x.png", false), WebResourceResponse("", "", null))
        assertEquals("a picture in it alone does not matter", 0, broken)
        client.onReceivedHttpError(web, request("https://${widgetHost("weather")}/index.html", true), WebResourceResponse("", "", null))
        screen.settle()
        assertEquals(1, broken)
        assertEquals(View.INVISIBLE, web.visibility)
        assertEquals("about:blank", shadowOf(web).lastLoadedUrl)
        assertEquals("nothing is served to it any more", 403, web.ask("https://api.example.com/v1")!!.statusCode)
    }

    /** Told a wrong kind, a page would not run its scripts or show its pictures. */
    @Test
    fun `each file is served as what it is`() {
        val web = page(zip())
        val kinds = mapOf("app.js" to "text/javascript", "lib.MJS" to "text/javascript", "look.css" to "text/css",
            "sun.svg" to "image/svg+xml", "odd.xyz1" to "application/octet-stream")
        for ((name, kind) in kinds) {
            File(disk.root, "weather/$name").writeText("x")
            val file = web.ask("https://${widgetHost("weather")}/$name")!!
            assertEquals(name, kind to "x", file.mimeType to file.text())
            assertEquals(name, if (name == "odd.xyz1") null else "utf-8", file.encoding)
        }
    }

    @Test
    fun `a page whose renderer is gone is given back`() {
        val web = page(zip())
        val client = shadowOf(web).webViewClient
        val why = object : RenderProcessGoneDetail() {
            override fun didCrash() = true
            override fun rendererPriorityAtExit() = 0
        }
        assertTrue("else Android stops the app", client.onRenderProcessGone(web, why))
        assertEquals(listOf(web), gone)
    }

    @Test
    fun `a picture is shown, unless another widget has the card by then`() {
        val file = disk.newFile("photo.png")
        file.outputStream().use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val photo = Widget("photo", file, html = false, from = null, to = null, stamp = 1L)
        assertNull(pages.bind(card, image, null, photo))
        screen.until { image.drawable != null }
        pages.bind(card, image, null, photo.copy(stamp = 2L))
        page(zip())
        Thread.sleep(100); screen.settle()
        assertNull(image.drawable)
    }

    @Test
    fun `the page is used again for the next widget, and put away for a picture`() {
        val web = page(zip())
        assertSame(web, pages.bind(card, image, web, zip("memo")))
        assertEquals(403, web.ask("https://${widgetHost("weather")}/index.html")!!.statusCode)
        pages.bind(card, image, web, Widget("photo", File(disk.root, "none.png"), html = false, from = null, to = null, stamp = 1L))
        assertEquals(View.GONE, web.visibility)
    }
}
