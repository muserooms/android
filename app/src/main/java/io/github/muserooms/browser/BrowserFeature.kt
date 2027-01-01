package io.github.muserooms.browser

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal object BrowserFeature : Feature {
    override val topic = "browser"
    override fun guide() = BrowserGuide.GUIDE
    override fun commands(scope: FeatureScope) = BrowserCommands(SpaceControls, BrowserControls, scope.checkPaired).all()
    /** The muse.ai panel's sign-in belongs to the owner too. CookieManager wants the main thread. */
    override suspend fun forgetOwner(context: Context) = withContext(Dispatchers.Main) {
        // An open page would still show what is theirs, and could keep something again until it has faded out.
        SpaceControls.close()
        delay(PAGE_GONE_MS)
        WebStorage.getInstance().deleteAllData()
        val cookies = CookieManager.getInstance()
        withTimeout(COOKIES_MS) { suspendCancellableCoroutine { done -> cookies.removeAllCookies { if (done.isActive) done.resume(Unit) } } }
        withContext(Dispatchers.IO) { cookies.flush() }
        // The pages themselves, as the disk keeps them. Any web view reaches the one cache of the app.
        WebView(context).run { clearCache(true); destroy() }
    }

    private const val COOKIES_MS = 10_000L
    private const val PAGE_GONE_MS = 600L
}
