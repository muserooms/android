package io.github.muserooms.ui.common

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import java.io.ByteArrayInputStream

/** Widget pages live under this made-up domain, one host per widget; it never reaches the network. */
internal const val WIDGET_DOMAIN = "widget.local"

/**
 * Makes the web pages of the app. Android loads its web engine with the first use of anything in `android.webkit` that
 * needs it, and keeps it, with a process of its own, until the app ends: tens of MB. So nothing else touches the engine before
 * there is a page.
 */
internal object WebViews {
    private var ready = false

    fun make(context: Context): WebView {
        if (!ready) {
            ready = true
            blockLocalServiceWorkers()
            CookieManager.getInstance().setAcceptCookie(true)
        }
        return WebView(context)
    }

    /**
     * Service workers' requests skip the WebViews' request hooks. A widget or room page could
     * register one to reach any host, so their scripts are refused for the made-up local hosts.
     * muse.ai's own workers are left alone.
     */
    private fun blockLocalServiceWorkers() = runCatching {
        ServiceWorkerController.getInstance().setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                val host = request.url.host.orEmpty()
                val local = host == WIDGET_DOMAIN || host.endsWith(".$WIDGET_DOMAIN") || host == "room.local"
                return if (local) blockedResponse() else null
            }
        })
    }.onFailure { Log.w("MuseRoomsWidget", "the pages' service workers are not fenced in", it) }
}

internal fun blockedResponse() =
    WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", null, ByteArrayInputStream(ByteArray(0)))
