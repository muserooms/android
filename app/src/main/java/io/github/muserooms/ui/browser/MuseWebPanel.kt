package io.github.muserooms.ui.browser

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.room.BrowserControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.MUSE_BLUE
import kotlinx.coroutines.Job

/**
 * The browser, full screen in the app's own WebView: muse.ai or any web page, opened when someone
 * asks Muse for it. A thin bar on top holds back, the address and close, so nothing else covers the
 * page; tapping the address types another one or words to search. Sign-in stays in the WebView's
 * cookies. Popups open as a layer over the page and close with it; a video's full screen covers
 * everything. The pages use the whole screen at its own density; only the bar follows the app's
 * scale ([geo]). [BrowserBar] is the bar and [WebPages] the pages; here is what lies over them and who works them.
 */
internal class MuseWebPanel(
    context: Context,
    private val geo: ScreenGeometry = ScreenGeometry.current,
    /** Asks the owner whether a site may play protected videos, see [WebPages.Host.askToPlay]. */
    private val askToPlay: (site: String, answer: (Boolean) -> Unit) -> Job? = { _, answer -> answer(false); null },
    /** Shows a page's own question, see [WebPages.Host.ask]. */
    private val askForPage: (PageQuestion) -> (() -> Unit)? = { null },
    private val onClose: () -> Unit,
) : FrameLayout(context) {
    private val barHost = object : BrowserBar.Host {
        override val address get() = pages.url
        override fun back() { this@MuseWebPanel.back() }
        override fun go(url: String) = pages.go(url)
        override fun switchControl() { if (BrowserControls.allowed.value) BrowserControls.takeOver() else BrowserControls.handToMuse() }
        override fun switchDesktop() {
            desktop.on = !desktop.on
            bar.showDesktop(desktop.on)
            pages.setDesktop(desktop.on)
        }
        override fun close() = onClose()
    }
    private val pagesHost = object : WebPages.Host {
        override fun pageChanged() = bar.showSite()
        override fun loaded(percent: Int) = bar.showProgress(percent)
        override fun showFull(view: View, done: WebChromeClient.CustomViewCallback) = enterFullScreen(view, done)
        override fun leaveFull() = exitFullScreen()
        // Opens again unless that failed too; then the browser closes.
        override fun crashed(url: String?) {
            if (shown) post { if (shown && pages.isEmpty) { if (url != null) open(url) else onClose() } }
        }
        override fun askToPlay(site: String, answer: (Boolean) -> Unit) = this@MuseWebPanel.askToPlay(site, answer)
        // A page may ask again and again: not while the browser fades out.
        override fun ask(question: PageQuestion) = if (shown) askForPage(question) else null
    }
    private val desktop = DesktopMode(context)
    private val pagePlace = FrameLayout(context)
    private val pages: WebPages = WebPages(context, pagePlace, pagesHost, desktop.on)
    private val bar: BrowserBar = BrowserBar(context, geo, barHost)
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
    private val teardown = Runnable { if (!shown) pages.free() }

    val isOpen: Boolean get() = shown

    init {
        setBackgroundColor(BACKGROUND)
        isClickable = true
        addView(pagePlace, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = bar.tall })
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, bar.tall))
        museFrame.apply {
            background = GradientDrawable().apply {
                setColor(0x141A6EF0)
                setStroke(geo.px(3), MUSE_BLUE)
            }
            isClickable = true
            visibility = View.GONE
            setOnClickListener { bar.nudgeControl() }
        }
        addView(museFrame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = bar.tall })
        showControl(BrowserControls.allowed.value)
        bar.showDesktop(desktop.on)
        CookieManager.getInstance().setAcceptCookie(true)
    }

    /** The switch as it stands. */
    fun showControl(on: Boolean) = bar.showControl(on)

    /** Muse works the browser ([muse]) or the person does: the frame, the button and the address follow. */
    fun setMuseWorking(muse: Boolean) {
        if (museWorking == muse) return
        museWorking = muse
        removeCallbacks(idleCheck)
        if (muse) {
            museFrame.alpha = 0f
            museFrame.visibility = View.VISIBLE
            museFrame.animate().alpha(1f).setDuration(220L).start()
            postDelayed(idleCheck, 2_000L)
        } else {
            museFrame.animate().alpha(0f).setDuration(220L).withEndAction { museFrame.visibility = View.GONE }.start()
        }
        bar.setMuseWorks(muse)
    }

    private fun enterFullScreen(view: View, done: WebChromeClient.CustomViewCallback) {
        exitFullScreen()
        bar.endTyping()
        fullView = view
        fullDone = done
        view.setBackgroundColor(Color.BLACK)
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun exitFullScreen() {
        val v = fullView ?: return
        fullView = null
        removeView(v)
        fullDone?.onCustomViewHidden()
        fullDone = null
    }

    fun open(url: String) {
        if (!shown) BrowserControls.reset()
        shown = true
        removeCallbacks(teardown)
        exitFullScreen()
        bar.endTyping()
        pages.open(url)
        bar.showSite(url)
    }

    /** Runs [script] in the page shown, for Muse; null when the browser is closed. */
    suspend fun eval(script: String): String? = if (shown) pages.eval(script) else null

    /** Waits until the page shown has loaded, at most [maxMs]. */
    suspend fun settle(maxMs: Long) = pages.settle(maxMs) { shown }

    /** Leaves typing or a video's full screen, closes a popup, steps back a page, or returns false at the first page. */
    fun back(fromMuse: Boolean = false): Boolean {
        if (fullView != null) { exitFullScreen(); return true }
        // The person pressing back while Muse works takes the browser over.
        if (museWorking && !fromMuse) { BrowserControls.takeOver(); return true }
        if (bar.typing) { bar.endTyping(); return true }
        return pages.back()
    }

    /**
     * Closes the browser; the sign-in cookies are kept. The pages stay while the panel fades out
     * ([fadeMs]), then go, unless it opens again meanwhile; 0 frees them at once.
     */
    fun release(fadeMs: Long = 0L) {
        shown = false
        pages.dropQuestions()
        BrowserControls.reset()
        exitFullScreen()
        bar.endTyping()
        removeCallbacks(teardown)
        if (fadeMs > 0) postDelayed(teardown, fadeMs) else pages.free()
    }

    private companion object {
        const val BACKGROUND = 0xFF11172E.toInt()
    }
}
