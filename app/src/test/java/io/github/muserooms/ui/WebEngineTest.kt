package io.github.muserooms.ui

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.RoboCookieManager
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.ServiceWorkerWebSettings
import android.webkit.WebResourceRequest
import io.github.muserooms.QuietInsetsThread
import io.github.muserooms.service.MuseRoomsRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Each of these loads Android's web engine, which takes tens of MB until the app ends. */
private val engine = mutableListOf<String>()
private var workers: ServiceWorkerClient? = null

@Implements(CookieManager::class)
class CookiesOfTheEngine {
    companion object {
        private val cookies = RoboCookieManager()
        @JvmStatic @Implementation fun getInstance(): CookieManager = cookies.also { engine += "cookies" }
    }
}

@Implements(ServiceWorkerController::class)
class WorkersOfTheEngine {
    companion object {
        @JvmStatic @Implementation fun getInstance(): ServiceWorkerController {
            engine += "workers"
            @Suppress("DEPRECATION")
            return object : ServiceWorkerController() {
                override fun getServiceWorkerWebSettings(): ServiceWorkerWebSettings = error("not used")
                override fun setServiceWorkerClient(client: ServiceWorkerClient?) { workers = client }
            }
        }
    }
}

@RunWith(FirstStart::class)
@Config(shadows = [QuietInsetsThread::class, CookiesOfTheEngine::class, WorkersOfTheEngine::class])
class WebEngineTest {
    @Before fun place() { placeForTheApp() }
    @After fun close() = MuseRoomsRuntime.pages.close()

    private fun request(url: String) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = false
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    @Test
    fun `the web engine is not loaded before there is a page, and then it is fenced in first`() {
        val running = Robolectric.buildActivity(MainActivity::class.java).setup()
        val screen = OnScreen.of(running.get())
        screen.pass(5_000)
        assertEquals("nothing at the start", emptyList<String>(), engine)

        MuseRoomsRuntime.pages.show(); screen.pass(1_000)
        assertNotNull(MuseRoomsRuntime.pages.open.value)
        assertEquals("workers", engine.first())
        for (url in listOf("https://w1.widget.local/sw.js", "https://widget.local/sw.js", "https://room.local/sw.js"))
            assertEquals(url, 403, workers!!.shouldInterceptRequest(request(url))?.statusCode)
        assertNull("a site's own", workers!!.shouldInterceptRequest(request("https://muse.ai/sw.js")))

        // What a site signed in is kept as the browser closes.
        engine.clear()
        MuseRoomsRuntime.pages.close(); screen.pass(1_000)
        assertEquals(listOf("cookies"), engine)
        running.pause().stop().destroy()
        assertEquals("nothing more to keep", listOf("cookies"), engine)
    }
}
