package io.github.muserooms.ui.browser

import android.content.Context
import android.webkit.WebSettings
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/** Whether the browser asks sites for their pages for computers. One setting for all sites, kept until it is changed. */
internal class DesktopMode(context: Context) {
    private val prefs = context.getSharedPreferences("browser", Context.MODE_PRIVATE)

    var on: Boolean
        get() = prefs.getBoolean("desktop", false)
        set(value) = prefs.edit().putBoolean("desktop", value).apply()
}

/** How one page tells sites what it runs on: as the Chrome of a phone, or of a computer. */
internal class SiteIdentity(private val settings: WebSettings) {
    private val phone = plainChrome(settings.userAgentString)
    private val phoneHints = if (HINTS) WebSettingsCompat.getUserAgentMetadata(settings) else null

    fun use(desktop: Boolean) {
        settings.userAgentString = if (desktop) computer(phone) else phone
        // Sites ask for this apart from the user agent, and the two must not disagree.
        phoneHints?.let { hints ->
            WebSettingsCompat.setUserAgentMetadata(settings, if (!desktop) hints else
                UserAgentMetadata.Builder(hints).setMobile(false).setPlatform("Linux").setPlatformVersion("").setModel("").setArchitecture("x86").setBitness(64).build())
        }
        // A page made for a wide window is shown whole, and two fingers bring its small text closer.
        settings.useWideViewPort = desktop
        settings.loadWithOverviewMode = desktop
        settings.builtInZoomControls = desktop
        settings.displayZoomControls = false
    }

    companion object {
        private val HINTS get() = WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)

        /** A plain Chrome user agent: some sign-in pages refuse ones marked as an in-app WebView. */
        fun plainChrome(agent: String) = agent.replace("; wv)", ")").replace(Regex("Version/\\S+ "), "")

        /** What Chrome on Android says too when asked for a site's desktop page. */
        fun computer(agent: String) = agent.replaceFirst(Regex("\\([^()]*(\\([^()]*\\)[^()]*)*\\)"), "(X11; Linux x86_64)").replace(" Mobile ", " ")
    }
}
