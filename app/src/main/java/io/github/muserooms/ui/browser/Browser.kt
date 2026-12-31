package io.github.muserooms.ui.browser

import android.app.Activity
import android.view.View
import io.github.muserooms.ask.ProtectedVideo
import io.github.muserooms.room.BrowserControls
import io.github.muserooms.room.SpaceControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.settings.MuseCards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The web page over the room ([panel]), as the features ask for it. [onUsed]: Muse did a step on the page. */
internal class Browser(activity: Activity, geo: ScreenGeometry, onUsed: () -> Unit) {
    private var scope: CoroutineScope? = null
    private val dialogs = PageDialogs(activity, MuseCards(activity, geo.scale, onUsed))
    val panel = MuseWebPanel(activity, geo, { site, answer -> scope?.launch { answer(ProtectedVideo.mayPlay(site)) } }, dialogs::ask) { SpaceControls.close() }
        .apply { visibility = View.GONE }
    val isOpen get() = panel.isOpen

    init {
        // Muse reads and uses the page shown; each step counts as use, so the browser stays open.
        BrowserControls.bridge = PageBridge(panel, onUsed)
    }

    /** Opens and closes the page as asked; [onAsked] comes before each, [onChanged] after. */
    fun follow(scope: CoroutineScope, onAsked: () -> Unit, onChanged: () -> Unit) {
        this.scope = scope
        scope.launch { BrowserControls.allowed.collect { panel.showControl(it) } }
        scope.launch { BrowserControls.control.collect { panel.setMuseWorking(it == BrowserControls.Control.MUSE) } }
        scope.launch {
            SpaceControls.open.collect { req ->
                onAsked()
                // The page stays while the panel fades out, then goes.
                if (req != null) panel.open(req.url) else { panel.release(fadeMs = 420L); ProtectedVideo.browserClosed() }
                onChanged()
            }
        }
    }

    /** One page back, or out of the browser. */
    fun back() { if (!panel.back()) SpaceControls.close() }

    /** Has it closed, if it is open. */
    fun close() { if (isOpen) SpaceControls.close() }

    fun release() {
        BrowserControls.bridge = null
        panel.release()
    }
}
