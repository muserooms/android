package io.github.muserooms.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Message
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.room.BrowserControls
import io.github.muserooms.room.SpaceControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.MUSE_BLUE

/**
 * The browser, full screen in the app's own WebView: muse.ai or any web page, opened when someone
 * asks Muse for it. A thin bar on top holds back, the address and close, so nothing else covers the
 * page; tapping the address types another one or words to search. Sign-in stays in the WebView's
 * cookies. Popups open as a layer over the page and close with it; a video's full screen covers
 * everything. The pages use the whole screen at its own density; only the bar follows the app's
 * scale ([geo]).
 */
@SuppressLint("SetJavaScriptEnabled")
class MuseWebPanel(
    context: Context,
    private val geo: ScreenGeometry = ScreenGeometry.current,
    private val onClose: () -> Unit,
) : FrameLayout(context) {
    /** The bar: the settings screen's look (its colour, round outlined buttons, line icons), kept low for the page. */
    private val bar = geo.px(52)
    private val pages = FrameLayout(context)
    private val stack = ArrayList<WebView>()
    /** Back while typing closes the keyboard and leaves typing too, back to the site's name. */
    private val address = object : EditText(context) {
        override fun onKeyPreIme(keyCode: Int, event: android.view.KeyEvent): Boolean {
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP && hasFocus()) {
                endTyping()
                return true
            }
            return super.onKeyPreIme(keyCode, event)
        }
    }
    private val progress = View(context)
    /** The switch "let Muse do it", between the address and close. */
    private val control = TextView(context)
    /** Over the page while Muse works it: a blue frame that takes the touches. */
    private val museFrame = View(context)
    private var museWorking = false
    private val idleCheck = object : Runnable {
        override fun run() {
            BrowserControls.checkIdle()
            if (museWorking) postDelayed(this, 2_000L)
        }
    }
    /** A video's full screen, over the bar and pages, while one plays so. */
    private var fullView: View? = null
    private var fullDone: WebChromeClient.CustomViewCallback? = null
    /** Whether the browser is meant to be open; the pages go only after the panel has faded out. */
    private var shown = false
    private val teardown = Runnable { if (!shown) freePages() }

    private fun outline(radius: Float) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(0x12FFFFFF)
        setStroke(maxOf(1, geo.px(1)), 0x2BFFFFFF)
    }

    init {
        setBackgroundColor(BACKGROUND)
        isClickable = true
        addView(pages, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = bar })
        // A hairline under the bar, as under the settings title.
        addView(View(context).apply { setBackgroundColor(0x14FFFFFF) }, LayoutParams(LayoutParams.MATCH_PARENT, maxOf(1, geo.px(1))).apply { topMargin = bar - maxOf(1, geo.px(1)) })
        val size = geo.px(40)
        val top = (bar - size) / 2
        fun button(icon: Int, description: String, action: () -> Unit) = android.widget.ImageView(context).apply {
            setImageResource(icon)
            scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            val pad = geo.px(10)
            setPadding(pad, pad, pad, pad)
            background = outline(size / 2f)
            contentDescription = description
            setOnClickListener { action() }
        }
        addView(button(R.drawable.ic_chevron_left, context.getString(R.string.cd_back)) { back() },
            LayoutParams(size, size).apply { leftMargin = geo.px(12); topMargin = top })
        address.apply {
            setTextColor(0xE6FFFFFF.toInt())
            setHintTextColor(0x80FFFFFF.toInt())
            highlightColor = 0x661A6EF0
            hint = context.getString(R.string.browser_address_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, geo.pxF(16f))
            gravity = Gravity.CENTER
            maxLines = 1
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(geo.px(16), 0, geo.px(16), 0)
            background = outline(size / 2f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            setSelectAllOnFocus(true)
            // Typing only after a tap: never focused on its own when the panel opens.
            isFocusable = false
            isFocusableInTouchMode = false
            setOnClickListener {
                if (hasFocus()) return@setOnClickListener
                isFocusableInTouchMode = true
                requestFocus()
            }
            // Typing shows the whole address; otherwise the site's name.
            setOnFocusChangeListener { _, focused ->
                if (focused) {
                    // Readable: %E3%83... shown as the letters it stands for.
                    setText(stack.lastOrNull()?.url?.let { runCatching { android.net.Uri.decode(it) }.getOrDefault(it) }.orEmpty())
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    selectAll()
                    context.getSystemService(InputMethodManager::class.java)?.showSoftInput(this, 0)
                } else {
                    context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
                    isFocusable = false
                    isFocusableInTouchMode = false
                    gravity = Gravity.CENTER
                    showLabel()
                }
            }
            setOnEditorActionListener { _, action, _ ->
                if (action != EditorInfo.IME_ACTION_GO && action != EditorInfo.IME_NULL) return@setOnEditorActionListener false
                val url = runCatching { SpaceControls.addressFor(text.toString()) }.getOrNull()
                endTyping()
                if (url != null) stack.lastOrNull()?.loadUrl(url)
                true
            }
        }
        // Back, the address, the control button and close, 8 apart.
        val gap = geo.px(8)
        val controlW = geo.px(150)
        val closeLeft = geo.widthPx - geo.px(12) - size
        val controlLeft = closeLeft - gap - controlW
        val addressLeft = geo.px(12) + size + gap
        addView(address, LayoutParams(controlLeft - gap - addressLeft, size).apply { leftMargin = addressLeft; topMargin = top })
        control.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, geo.pxF(15f))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setOnClickListener {
                if (BrowserControls.allowed.value) BrowserControls.takeOver() else BrowserControls.handToMuse()
            }
        }
        addView(control, LayoutParams(controlW, size).apply { leftMargin = controlLeft; topMargin = top })
        museFrame.apply {
            background = GradientDrawable().apply {
                setColor(0x141A6EF0)
                setStroke(geo.px(3), MUSE_BLUE)
            }
            isClickable = true
            visibility = View.GONE
            // A touch on the page while Muse works points at the switch.
            setOnClickListener {
                control.animate().cancel()
                control.scaleX = 1.12f; control.scaleY = 1.12f
                control.animate().scaleX(1f).scaleY(1f).setDuration(260L).start()
            }
        }
        addView(museFrame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = bar })
        showControl()
        // A thin line under the bar while a page loads.
        progress.setBackgroundColor(MUSE_BLUE)
        progress.visibility = View.INVISIBLE
        addView(progress, LayoutParams(0, geo.px(2)).apply { topMargin = bar - geo.px(2) })
        addView(button(R.drawable.ic_close, context.getString(R.string.cd_close)) { onClose() },
            LayoutParams(size, size).apply { leftMargin = closeLeft; topMargin = top })
        CookieManager.getInstance().setAcceptCookie(true)
    }

    private fun showLabel() {
        if (address.hasFocus()) return
        val site = SpaceControls.label(stack.lastOrNull()?.url)
        address.setText(if (museWorking) context.getString(R.string.browser_muse_working, site) else site)
    }

    /** Muse works the browser ([muse]) or the person does: the frame, the button and the address follow. */
    fun setMuseWorking(muse: Boolean) {
        if (museWorking == muse) return
        museWorking = muse
        if (muse) {
            endTyping()
            museFrame.alpha = 0f
            museFrame.visibility = View.VISIBLE
            museFrame.animate().alpha(1f).setDuration(220L).start()
            removeCallbacks(idleCheck)
            postDelayed(idleCheck, 2_000L)
        } else {
            museFrame.animate().alpha(0f).setDuration(220L).withEndAction { museFrame.visibility = View.GONE }.start()
            removeCallbacks(idleCheck)
        }
        address.isClickable = !muse
        showLabel()
    }

    /** The switch as it stands: blue while on. */
    fun showControl(on: Boolean = BrowserControls.allowed.value) {
        val r = geo.pxF(20f)
        control.setText(R.string.browser_hand_to_muse)
        control.setTextColor(if (on) Color.WHITE else 0xB3FFFFFF.toInt())
        control.background = if (on) GradientDrawable().apply { cornerRadius = r; setColor(MUSE_BLUE) } else outline(r)
        control.isSelected = on
    }

    private fun endTyping() {
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(address.windowToken, 0)
        address.clearFocus()
    }

    private fun setProgress(view: WebView, percent: Int) {
        if (view !== stack.lastOrNull()) return
        loading = percent < 100
        if (percent >= 100) { progress.visibility = View.INVISIBLE; return }
        progress.layoutParams = progress.layoutParams.apply { width = geo.widthPx * maxOf(percent, 5) / 100 }
        progress.visibility = View.VISIBLE
    }

    private fun exitFullScreen() {
        val v = fullView ?: return
        fullView = null
        removeView(v)
        fullDone?.onCustomViewHidden()
        fullDone = null
    }

    val isOpen: Boolean get() = shown

    fun open(url: String) {
        if (!shown) BrowserControls.reset()
        shown = true
        removeCallbacks(teardown)
        exitFullScreen()
        endTyping()
        if (stack.isEmpty()) push(newWebView())
        while (stack.size > 1) pop()
        stack[0].loadUrl(url)
        address.setText(SpaceControls.label(url))
    }

    /** Runs [script] in the page shown, for Muse; null when the browser is closed. */
    suspend fun eval(script: String): String? {
        val top = stack.lastOrNull()?.takeIf { shown } ?: return null
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val answer = { value: String? -> if (cont.isActive) cont.resume(value) {} }
            asked += answer
            top.evaluateJavascript(script) { asked -= answer; answer(it) }
        }
    }

    /** Scripts that wait for their answer: a page that crashed never gives one. */
    private val asked = ArrayList<(String?) -> Unit>()
    private var crashedAt = Long.MIN_VALUE / 2

    /** The renderer of all pages went away: they are of no use any more. The page opens again once; if that fails too, the browser closes. */
    private fun onCrash(gone: WebView) {
        // Told for each of them; the first time clears them all.
        if (gone !in stack) return
        val url = stack.first().url
        val now = android.os.SystemClock.elapsedRealtime()
        val again = url != null && now - crashedAt > CRASH_AGAIN_MS
        crashedAt = now
        exitFullScreen()
        stack.forEach { pages.removeView(it); it.destroy() }
        stack.clear()
        loading = false
        asked.toList().also { asked.clear() }.forEach { it(null) }
        if (shown) post { if (shown && stack.isEmpty()) { if (again) open(url!!) else onClose() } }
    }

    /** Waits until the page shown has loaded, at most [maxMs]; a moment first, for a click to start one. */
    suspend fun settle(maxMs: Long) {
        kotlinx.coroutines.delay(400L)
        val until = android.os.SystemClock.uptimeMillis() + maxMs
        while (shown && loading && android.os.SystemClock.uptimeMillis() < until) kotlinx.coroutines.delay(150L)
    }

    /** Whether the page shown is still loading. */
    private var loading = false

    /** Leaves typing or a video's full screen, closes a popup, steps back a page, or returns false at the first page. */
    fun back(fromMuse: Boolean = false): Boolean {
        if (fullView != null) { exitFullScreen(); return true }
        // The person pressing back while Muse works takes the browser over.
        if (museWorking && !fromMuse) { BrowserControls.takeOver(); return true }
        if (address.hasFocus()) { endTyping(); return true }
        val top = stack.lastOrNull() ?: return false
        return when {
            top.canGoBack() -> { top.goBack(); true }
            // Pages Muse opened by script have no user tap, and Chromium leaves them out of
            // canGoBack; the history still has them, so the page steps back itself.
            top.copyBackForwardList().currentIndex > 0 -> { top.evaluateJavascript("history.back()", null); true }
            stack.size > 1 -> { pop(); true }
            else -> false
        }
    }

    /**
     * Closes the browser; the sign-in cookies are kept. The pages stay while the panel fades out
     * ([fadeMs]), then go, unless it opens again meanwhile; 0 frees them at once.
     */
    fun release(fadeMs: Long = 0L) {
        shown = false
        BrowserControls.reset()
        exitFullScreen()
        endTyping()
        removeCallbacks(teardown)
        if (fadeMs > 0) postDelayed(teardown, fadeMs) else freePages()
    }

    private fun freePages() {
        while (stack.isNotEmpty()) pop()
        CookieManager.getInstance().flush()
    }

    private fun push(view: WebView) {
        stack.add(view)
        pages.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun pop() {
        discard(stack.last())
        progress.visibility = View.INVISIBLE
        showLabel()
    }

    private fun discard(view: WebView) {
        stack.remove(view)
        pages.removeView(view)
        view.stopLoading()
        view.destroy()
    }

    private fun newWebView(): WebView = WebView(context).apply {
        setBackgroundColor(Color.WHITE)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION") databaseEnabled = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            allowFileAccess = false
            allowContentAccess = false
            // A plain Chrome user agent: some sign-in pages refuse ones marked as an in-app WebView.
            userAgentString = userAgentString.replace("; wv)", ")").replace(Regex("Version/\\S+ "), "")
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webViewClient = object : WebViewClient() {
            // Any http(s) page; app links (intent:, market:) would leave the kiosk, so they do nothing.
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                if (!SpaceControls.mayNavigate(req.url.scheme, req.url.host)) return true
                val page = req.url.toString()
                val secured = SpaceControls.secured(page)
                // A site that sends its https page back to http would go round for ever: that one shows its error.
                if (!req.isForMainFrame || secured == page) return false
                val now = android.os.SystemClock.elapsedRealtime()
                if (secured == lastSecured && now - securedAt < ROUND_MS) return false
                lastSecured = secured
                securedAt = now
                view.loadUrl(secured)
                return true
            }
            private var lastSecured: String? = null
            private var securedAt = 0L
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (view === stack.lastOrNull()) showLabel()
                setProgress(view, 0)
            }
            // Unhandled, Android would stop the whole app with it.
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                android.util.Log.w("MuseRoomsBrowser", "the page's renderer is gone (crashed: ${detail.didCrash()})")
                onCrash(view)
                return true
            }
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (view === stack.lastOrNull()) showLabel()
            }
            override fun onPageFinished(view: WebView, url: String) {
                if (view === stack.lastOrNull()) showLabel()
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
            override fun onPermissionRequest(request: PermissionRequest) = request.deny()
            override fun onProgressChanged(view: WebView, newProgress: Int) = setProgress(view, newProgress)
            // A video's full screen button: the video covers the whole screen until it leaves.
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                exitFullScreen()
                endTyping()
                fullView = view
                fullDone = callback
                view.setBackgroundColor(Color.BLACK)
                addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            }
            override fun onHideCustomView() = exitFullScreen()
        }
    }

    private companion object {
        /** A page that crashes twice within this time is not opened again. */
        const val CRASH_AGAIN_MS = 60_000L
        /** A page that comes back as http this soon was sent there by its https one. */
        const val ROUND_MS = 10_000L
        /** The page and the popups over it. */
        const val MAX_LAYERS = 4
        const val BACKGROUND = 0xFF11172E.toInt()
        const val MUSE_BLUE = 0xFF1A6EF0.toInt()
    }
}
