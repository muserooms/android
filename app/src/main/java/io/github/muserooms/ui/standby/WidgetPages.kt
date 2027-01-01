package io.github.muserooms.ui.standby

import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.files.Pictures
import io.github.muserooms.widget.Widget
import io.github.muserooms.widget.WidgetHosts
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Loads a widget's page or picture into a card, and keeps the page to its own files and the hosts the owner allowed. */
internal class WidgetPages(
    private val context: Context,
    private val scope: CoroutineScope,
    /** The width a page is laid out at, in CSS px. */
    private val paneW: Int,
    /** The page's renderer is gone: the page is of no use any more. */
    private val onGone: (WebView) -> Unit,
    /** A page could not load: its files may be gone. */
    private val onBroken: () -> Unit,
) {
    /** Shows [w] in [card]: HTML in a WebView made on first use (returned), a picture in [image]. */
    fun bind(card: FrameLayout, image: ImageView, existing: WebView?, w: Widget): WebView? {
        if (!w.html) {
            existing?.let { it.loadUrl("about:blank"); it.visibility = View.GONE }
            // Decode off the UI thread; drop the result if another widget took the card meanwhile.
            image.tag = w.file to w.stamp
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { Pictures.load(w.file) }
                if (image.tag == (w.file to w.stamp)) image.setImageBitmap(bitmap)
            }
            return existing
        }
        val web = existing ?: newPage().also { card.addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        image.tag = null
        val host = widgetHost(w.name)
        if (w.bundle) {
            web.tag = WidgetPage(w.file.parentFile, host, w.hosts.reachable)
            web.loadUrl("https://$host/index.html")
        } else {
            web.tag = WidgetPage(null, host, w.hosts.reachable)
            val html = runCatching { w.file.readText() }.getOrDefault("")
            web.loadDataWithBaseURL("https://$host/", withViewport(html, paneW, w.hosts.reachable), "text/html", "utf-8", null)
        }
        web.visibility = View.VISIBLE
        image.setImageDrawable(null)
        return web
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private fun newPage() = WebView(context).also { v ->
        v.setBackgroundColor(Color.TRANSPARENT)
        v.isVerticalScrollBarEnabled = false
        v.isHorizontalScrollBarEnabled = false
        v.settings.javaScriptEnabled = true
        v.settings.domStorageEnabled = true
        v.settings.allowFileAccess = false
        v.settings.allowContentAccess = false
        // Pages are laid out at the card's size in CSS px (see withViewport), then scaled to fit:
        // at this screen's density 1 CSS px would otherwise be 1.22 px and a 448 px page would spill.
        v.settings.useWideViewPort = true
        v.settings.loadWithOverviewMode = true
        v.settings.setSupportZoom(false)
        // WebRTC reaches any address, LAN included, and neither the request hook nor the CSP sees
        // it: remove it in every frame before the page's own code runs.
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(v, NO_WEBRTC_JS, setOf("*"))
        }
        v.webViewClient = Client()
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest) = true
        // Each widget has its own origin (https://<hash of its name>.widget.local/), so pages
        // cannot share storage. A zip widget's files are served from its folder there. Other
        // requests go out only to hosts the owner allowed for this widget; the rest are refused.
        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
            val page = view.tag as? WidgetPage ?: return blockedResponse()
            // A single-file page is handed over as data (its main frame comes as data:); leave that alone.
            if (req.isForMainFrame && req.url.scheme == "data") return null
            val host = req.url.host.orEmpty()
            if (host == WIDGET_DOMAIN || host.endsWith(".$WIDGET_DOMAIN")) {
                if (host != page.host) return blockedResponse()
                return page.root?.let { widgetFile(it, req.url, page.host, page.allowed) } ?: blockedResponse()
            }
            return if (WidgetHosts.allows(page.allowed, req.url.scheme, req.url.host)) null else blockedResponse()
        }
        // Unhandled, Android would stop the whole app with it.
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            android.util.Log.w("MuseRoomsWidget", "the widgets' renderer is gone (crashed: ${detail.didCrash()})")
            onGone(view)
            return true
        }
        // A page that cannot load (its files gone) shows nothing rather than the browser's error page.
        override fun onReceivedHttpError(view: WebView, req: WebResourceRequest, res: WebResourceResponse) {
            android.util.Log.w("MuseRoomsWidget", "Widget request ${req.url.scheme}://${req.url.host}${req.url.path} got HTTP ${res.statusCode}")
            if (req.isForMainFrame) dropBroken(view)
        }
        override fun onReceivedError(view: WebView, req: WebResourceRequest, err: WebResourceError) {
            android.util.Log.w("MuseRoomsWidget", "Widget request ${req.url.scheme}://${req.url.host}${req.url.path} failed: ${err.description}")
            if (req.isForMainFrame) dropBroken(view)
        }
    }

    private fun dropBroken(view: WebView) {
        view.tag = null
        view.visibility = View.INVISIBLE
        view.post { view.loadUrl("about:blank") }
        onBroken()
    }

    /** What a widget's WebView may load: its unpacked folder (a zip widget) and the hosts the owner allowed. */
    private data class WidgetPage(val root: File?, val host: String, val allowed: Set<String>)

    /**
     * One file of a zip widget for its page, or null to leave the request alone (other hosts).
     * Paths that climb out of the folder, and missing files, get a 404.
     */
    private fun widgetFile(root: File, url: android.net.Uri, host: String, allowed: Set<String>): WebResourceResponse? {
        if (url.host != host) return null
        val f = widgetFileAt(root, url.path)
            ?: return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, java.io.ByteArrayInputStream(ByteArray(0)))
        val ext = f.extension.lowercase()
        val mime = when (ext) {
            "js", "mjs" -> "text/javascript"
            "json" -> "application/json"
            "css" -> "text/css"
            "html", "htm" -> "text/html"
            "svg" -> "image/svg+xml"
            else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        val text = mime.startsWith("text/") || mime == "application/json" || mime == "image/svg+xml"
        val body: java.io.InputStream = if (mime == "text/html") {
            java.io.ByteArrayInputStream(withViewport(f.readText(), paneW, allowed).toByteArray())
        } else f.inputStream()
        // No caching: data.json changes under the same name.
        return WebResourceResponse(mime, if (text) "utf-8" else null, 200, "OK",
            mapOf("Cache-Control" to "no-store", "Content-Security-Policy" to WidgetHosts.csp(allowed)), body)
    }
}

private fun blockedResponse() =
    WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", null, java.io.ByteArrayInputStream(ByteArray(0)))

/**
 * Service workers' requests skip the WebViews' request hooks. A widget or room page could
 * register one to reach any host, so their scripts are refused for the made-up local hosts.
 * muse.ai's own workers are left alone.
 */
internal fun blockLocalServiceWorkers() = runCatching {
    android.webkit.ServiceWorkerController.getInstance().setServiceWorkerClient(object : android.webkit.ServiceWorkerClient() {
        override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
            val host = request.url.host.orEmpty()
            val local = host == WIDGET_DOMAIN || host.endsWith(".$WIDGET_DOMAIN") || host == "room.local"
            return if (local) blockedResponse() else null
        }
    })
}
