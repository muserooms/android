package io.github.muserooms.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Message
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import io.github.muserooms.room.SpaceControls
import java.util.WeakHashMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The pages of the browser, in [place]: the one opened, and the popups over it. They share one renderer, so when it crashes all
 * of them are gone.
 */
@SuppressLint("SetJavaScriptEnabled")
internal class WebPages(private val context: Context, private val place: FrameLayout, private val host: Host, private var desktop: Boolean = false) {
    interface Host {
        /** Another page shows, or the one shown is somewhere else. */
        fun pageChanged()
        fun loaded(percent: Int)
        /** A video covers the whole screen until [leaveFull]. */
        fun showFull(view: View, done: WebChromeClient.CustomViewCallback)
        fun leaveFull()
        /** All pages are gone; [url] is the one to open again, or null when it should not be. */
        fun crashed(url: String?)
        /** [site] wants to play a protected video; [answer] is given once, unless the job returned is cancelled. */
        fun askToPlay(site: String, answer: (Boolean) -> Unit): Job?
        /** Shows a page's own [question]; returns what takes it away, or null when it cannot be shown. */
        fun ask(question: PageQuestion): (() -> Unit)?
    }

    private val stack = ArrayList<WebView>()
    private val shown: WebView? get() = stack.lastOrNull()
    private val identities = WeakHashMap<WebView, SiteIdentity>()
    /** The videos that wait for the owner's answer. */
    private val videos = HashMap<PermissionRequest, Pair<WebView, Job?>>()
    /** What takes away the question a page waits for. */
    private val questions = HashMap<WebView, () -> Unit>()
    /** Whether the page shown is still loading. */
    private var loading = false
    /** Scripts that wait for their answer: a page that crashed never gives one. */
    private val asked = ArrayList<(String?) -> Unit>()
    private var crashedAt = Long.MIN_VALUE / 2

    val isEmpty get() = stack.isEmpty()
    val url: String? get() = shown?.url

    /** Opens [url] with no popup over it. */
    fun open(url: String) {
        if (stack.isEmpty()) push(newWebView())
        while (stack.size > 1) pop()
        stack[0].loadUrl(url)
    }

    /** Loads [url] in the page shown. */
    fun go(url: String) { shown?.loadUrl(url) }

    /** Asks sites for their pages for computers from now on ([on]), or for phones; the page shown loads anew. */
    fun setDesktop(on: Boolean) {
        desktop = on
        stack.forEach { identities[it]?.use(on) }
        shown?.reload()
    }

    /** Runs [script] in the page shown; null when there is none. */
    suspend fun eval(script: String): String? {
        val top = shown ?: return null
        return suspendCancellableCoroutine { cont ->
            val answer = { value: String? -> if (cont.isActive) cont.resume(value) {} }
            asked += answer
            top.evaluateJavascript(script) { asked -= answer; answer(it) }
        }
    }

    /** Waits until the page shown has loaded, at most [maxMs] and [whileOpen]; a moment first, for a click to start one. */
    suspend fun settle(maxMs: Long, whileOpen: () -> Boolean) {
        delay(400L)
        val until = SystemClock.uptimeMillis() + maxMs
        while (whileOpen() && loading && SystemClock.uptimeMillis() < until) delay(150L)
    }

    /** Steps back a page or closes a popup; false at the first page. */
    fun back(): Boolean {
        val top = shown ?: return false
        return when {
            top.canGoBack() -> { top.goBack(); true }
            // Pages Muse opened by script have no user tap, and Chromium leaves them out of
            // canGoBack; the history still has them, so the page steps back itself.
            top.copyBackForwardList().currentIndex > 0 -> { top.evaluateJavascript("history.back()", null); true }
            stack.size > 1 -> { pop(); true }
            else -> false
        }
    }

    /** The browser closes: no page's question may stay. */
    fun dropQuestions() = questions.values.toList().forEach { it() }

    fun free() {
        while (stack.isNotEmpty()) pop()
        CookieManager.getInstance().flush()
    }

    private fun push(view: WebView) {
        stack.add(view)
        place.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    private fun pop() {
        discard(stack.last())
        host.loaded(100)
        host.pageChanged()
    }

    private fun discard(view: WebView) {
        stack.remove(view)
        forgetVideos { it === view }
        questions[view]?.invoke()
        place.removeView(view)
        view.stopLoading()
        view.destroy()
    }

    private fun setProgress(view: WebView, percent: Int) {
        if (view !== shown) return
        loading = percent < 100
        host.loaded(percent)
    }

    /** The renderer of all pages went away: they are of no use any more. The page opens again once, not if that fails too. */
    private fun onCrash(gone: WebView) {
        // Told for each of them; the first time clears them all.
        if (gone !in stack) return
        val now = SystemClock.elapsedRealtime()
        val url = stack.first().url?.takeIf { now - crashedAt > CRASH_AGAIN_MS }
        crashedAt = now
        host.leaveFull()
        stack.forEach { place.removeView(it); it.destroy() }
        stack.clear()
        forgetVideos { true }
        dropQuestions()
        loading = false
        asked.toList().also { asked.clear() }.forEach { it(null) }
        host.crashed(url)
    }

    /** Every question of a page gets its answer, or the page would stand still. */
    private fun ask(view: WebView, kind: PageQuestion.Kind, url: String?, message: String?, result: JsResult, preset: String? = null): Boolean {
        val site = url?.let { Uri.parse(it).host } ?: url.orEmpty()
        val question = PageQuestion(kind, site, message.orEmpty(), preset.orEmpty()) { text ->
            questions -= view
            when {
                text == null -> result.cancel()
                result is JsPromptResult -> result.confirm(text)
                else -> result.confirm()
            }
        }
        val drop = if (view in stack) host.ask(question) else null
        if (drop == null) question.answer(null) else questions[view] = drop
        return true
    }

    private fun forgetVideos(of: (WebView) -> Boolean) {
        videos.filterValues { of(it.first) }.forEach { (request, asked) -> videos -= request; asked.second?.cancel() }
    }

    /** Only a protected video, and only for a site whose name is certain. Never the camera or the microphone. */
    private fun decide(view: WebView, request: PermissionRequest) {
        val site = request.origin.takeIf { it.scheme == "https" }?.host
        if (site == null || PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID !in request.resources) return request.deny()
        var now: Boolean? = null
        val job = host.askToPlay(site) { yes ->
            now = yes
            videos -= request
            if (yes) request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) else request.deny()
        }
        if (now == null) videos[request] = view to job
    }

    private fun newWebView(): WebView = WebView(context).apply {
        setBackgroundColor(Color.WHITE)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            allowFileAccess = false
            allowContentAccess = false
        }
        identities[this] = SiteIdentity(settings).also { it.use(desktop) }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webViewClient = object : WebViewClient() {
            // Any http(s) page; app links (intent:, market:) would leave the kiosk, so they do nothing.
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                if (!SpaceControls.mayNavigate(req.url.scheme, req.url.host)) return true
                val page = req.url.toString()
                val secured = SpaceControls.secured(page)
                // A site that sends its https page back to http would go round for ever: that one shows its error.
                if (!req.isForMainFrame || secured == page) return false
                val now = SystemClock.elapsedRealtime()
                if (secured == lastSecured && now - securedAt < ROUND_MS) return false
                lastSecured = secured
                securedAt = now
                view.loadUrl(secured)
                return true
            }
            private var lastSecured: String? = null
            private var securedAt = 0L
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                if (view === shown) host.pageChanged()
                setProgress(view, 0)
            }
            // Unhandled, Android would stop the whole app with it.
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Log.w("MuseRoomsBrowser", "the page's renderer is gone (crashed: ${detail.didCrash()})")
                onCrash(view)
                return true
            }
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (view === shown) host.pageChanged()
            }
            override fun onPageFinished(view: WebView, url: String) {
                if (view === shown) host.pageChanged()
                setProgress(view, 100)
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                // Each one takes tens of MB. A page may not fill the memory by itself; for a person the oldest popup makes room.
                if (stack.size >= MAX_LAYERS) {
                    if (!isUserGesture) return false
                    discard(stack[1])
                }
                val child = newWebView()
                push(child)
                (resultMsg.obj as WebView.WebViewTransport).webView = child
                resultMsg.sendToTarget()
                return true
            }
            override fun onCloseWindow(window: WebView) {
                if (stack.size > 1 && stack.last() === window) pop()
            }
            // No camera or microphone for the web page; the device's own call handles voice.
            override fun onPermissionRequest(request: PermissionRequest) = decide(this@apply, request)
            override fun onPermissionRequestCanceled(request: PermissionRequest) { videos.remove(request)?.second?.cancel() }
            override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult) = ask(view, PageQuestion.Kind.ALERT, url, message, result)
            override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult) = ask(view, PageQuestion.Kind.CONFIRM, url, message, result)
            override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult) =
                ask(view, PageQuestion.Kind.PROMPT, url, message, result, defaultValue)
            override fun onJsBeforeUnload(view: WebView, url: String?, message: String?, result: JsResult) = ask(view, PageQuestion.Kind.LEAVE, url, message, result)
            override fun onProgressChanged(view: WebView, newProgress: Int) = setProgress(view, newProgress)
            // A video's full screen button: the video covers the whole screen until it leaves.
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                host.showFull(view, callback)
            }
            override fun onHideCustomView() = host.leaveFull()
        }
    }

    private companion object {
        /** A page that crashes twice within this time is not opened again. */
        const val CRASH_AGAIN_MS = 60_000L
        /** A page that comes back as http this soon was sent there by its https one. */
        const val ROUND_MS = 10_000L
        /** The page and the popups over it. */
        const val MAX_LAYERS = 4
    }
}
