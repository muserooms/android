package io.github.muserooms.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A browser full screen on the Echo Show, in the app's own WebView: muse.ai (the owner's spaces)
 * or any web page, opened when someone asks Muse or typed into its address bar. Spaces have no
 * URL of their own or SDK API; the web app at muse.ai is the only way in, after the owner signs in
 * on the device once.
 */
internal class SpaceControls {
    /** Who works the page, and whether Muse may. */
    val browser = BrowserControls()
    /** The page to show, or null when muse.ai is closed. The stamp reopens the same page. */
    data class Request(val url: String, val stamp: Long = System.nanoTime())

    private val _open = MutableStateFlow<Request?>(null)
    val open: StateFlow<Request?> = _open

    fun show(url: String = WebAddress.HOME) { _open.value = Request(url) }

    /** The person at the screen closes the page, or the device does after a while unused. */
    fun close() = end(switchStays = false)

    /** The page goes for something else, which Muse may have caused: a switch that is off must not come on again through it. */
    fun putAway() = end(switchStays = true)

    private fun end(switchStays: Boolean) {
        if (_open.value != null) browser.closing(switchStays)
        _open.value = null
    }
}
