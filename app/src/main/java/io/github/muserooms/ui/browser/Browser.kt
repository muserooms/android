package io.github.muserooms.ui.browser

import android.app.Activity
import android.view.View
import io.github.muserooms.browser.BrowserControls
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.MuseCards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The web page over the room ([panel]), as the features ask for it. [onUsed]: Muse did a step on the page. */
internal class Browser(activity: Activity, geo: ScreenGeometry, private val pages: SpaceControls, onUsed: () -> Unit) {
    private val dialogs = PageDialogs(activity, MuseCards(activity, geo.scale, onUsed))
    val panel = MuseWebPanel(activity, pages.browser, geo, dialogs::ask) { pages.close() }
        .apply { visibility = View.GONE }
    val isOpen get() = panel.isOpen

    init {
        // Muse reads and uses the page shown; each step counts as use, so the browser stays open.
        pages.browser.bridge = PageBridge(panel, onUsed)
    }

    /** Opens and closes the page as asked: [onOpen] or [onClose] comes before, [onChanged] after. */
    fun follow(scope: CoroutineScope, onOpen: () -> Unit, onClose: () -> Unit, onChanged: () -> Unit) {
        scope.launch { pages.browser.allowed.collect { panel.showControl(it) } }
        scope.launch { pages.browser.control.collect { panel.setMuseWorking(it == BrowserControls.Control.MUSE) } }
        scope.launch {
            pages.open.collect { req ->
                if (req != null) onOpen() else onClose()
                // The page stays while the panel fades out, then goes.
                if (req != null) panel.open(req.url) else panel.release(fadeMs = 420L)
                onChanged()
            }
        }
    }

    /** One page back, or out of the browser. */
    fun back() { if (!panel.back()) pages.close() }

    /** Has it make room for what comes up, if it is open. */
    fun putAway() { if (isOpen) pages.putAway() }

    fun release() {
        pages.browser.bridge = null
        panel.release()
    }
}
