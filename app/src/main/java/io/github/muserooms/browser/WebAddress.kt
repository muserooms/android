package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure

/** Which address the browser opens, may go to, and shows. */
internal object WebAddress {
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
    fun of(raw: String): String {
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
}
