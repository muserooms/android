package io.github.muserooms.room

import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * A browser full screen on the Echo Show, in the app's own WebView: muse.ai (the owner's spaces)
 * or any web page, opened when someone asks Muse or typed into its address bar. Spaces have no
 * URL of their own or SDK API; the web app at muse.ai is the only way in, after the owner signs in
 * on the device once.
 */
object SpaceControls {
    const val HOME = "https://muse.ai/"
    private const val SEARCH = "https://www.google.com/search?q="

    /**
     * Whether the browser may move to a page: http and https pages only. App links (intent:,
     * market:) would leave the kiosk; file: and content: would read the device.
     */
    fun mayNavigate(scheme: String?, host: String?): Boolean {
        val s = scheme?.lowercase() ?: return false
        return (s == "https" || s == "http") && !host.isNullOrBlank()
    }

    /**
     * The page for what was typed or asked for: an http(s) address over https, a bare address
     * ("youtube.com", "muse.ai/spaces") over https, a path on muse.ai, else a web search.
     */
    fun addressFor(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return HOME
        if (t.startsWith("/")) return "https://muse.ai$t"
        val scheme = t.substringBefore("://", "").lowercase()
        if (scheme.isNotEmpty()) {
            if (scheme == "http" || scheme == "https") return secured(t)
            throw CommandFailure("invalid_params", "Only http and https pages can be opened")
        }
        val host = t.substringBefore('/').substringBefore('?').substringBefore(':')
        val bare = ' ' !in t && (host.contains('.') && !host.startsWith('.') && !host.endsWith('.') || host == "localhost")
        return if (bare) "https://$t" else SEARCH + java.net.URLEncoder.encode(t, "UTF-8")
    }

    /** The https address of an http page: Android opens nothing unencrypted here. */
    fun secured(url: String): String = if (url.startsWith("http://", ignoreCase = true)) "https://" + url.substring(7) else url

    /** What the address bar shows while not typed in: the site, without www. */
    fun label(url: String?): String {
        val u = url ?: return ""
        val site = u.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
        // A name and password before the "@" can look like another site.
        val host = site.substringAfterLast('@').substringBefore(':')
        return host.removePrefix("www.").ifEmpty { u }
    }

    /** The page to show, or null when muse.ai is closed. The stamp reopens the same page. */
    data class Request(val url: String, val stamp: Long = System.nanoTime())

    private val _open = MutableStateFlow<Request?>(null)
    val open: StateFlow<Request?> = _open

    fun show(url: String = HOME) { _open.value = Request(url) }

    /** The person at the screen closes the page, or the device does after a while unused. */
    fun close() = end(switchStays = false)

    /** The page goes for something else, which Muse may have caused: a switch that is off must not come on again through it. */
    fun putAway() = end(switchStays = true)

    private fun end(switchStays: Boolean) {
        if (_open.value != null) BrowserControls.closing(switchStays)
        _open.value = null
    }

    /** A page from what Muse or ADB sent (an address, a muse.ai path or words to search); empty: muse.ai. */
    fun resolve(raw: String): String = addressFor(raw)

    fun commands(guard: () -> Unit): List<Command> = listOf(
        Command(
            name = "display.open_browser",
            description = "Open a web page full screen on the Echo Show, in its own browser: muse.ai (your web app, " +
                "with the owner's spaces) by default, or any site or search when asked (\"open YouTube\", \"show the weather site\"). " +
                "Only when someone asks. They can type another address in its bar and close it with its close button.",
            optional = mapOf(
                "url" to Parameter(JsonType.STRING, "An http(s) address, a bare one like youtube.com, a muse.ai path, or words to search; default the muse.ai home page."),
            ),
        ) { params ->
            guard()
            if (_open.value != null) BrowserControls.checkAllowed()
            val url = resolve(params.optString("url", ""))
            show(url)
            JSONObject().put("opened", url)
                .put("note", "If the site asks to sign in, the person does it on the screen themselves.")
        },
        Command(
            name = "display.close_browser",
            description = "Close the browser on the Echo Show and return to the home screen.",
        ) {
            guard()
            val was = _open.value != null
            putAway()
            JSONObject().put("closed", was)
        },
    )

    const val GUIDE = """
## The browser on the screen
- When someone asks to open a site, a search, muse.ai or a space on the screen, call `display.open_browser` (url: the address, or words to search; empty for muse.ai). `display.close_browser` closes it. Only on request.
- It is a plain browser in the app: the person can tap and type in it too."""
}
