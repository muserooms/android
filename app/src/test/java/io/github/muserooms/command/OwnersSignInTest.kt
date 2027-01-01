package io.github.muserooms.command

import android.os.Looper
import android.webkit.CookieManager
import io.github.muserooms.room.SpaceControls
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The device goes to someone else: the browser is signed in nowhere any more. */
@RunWith(RobolectricTestRunner::class)
class OwnersSignInTest {
    private val browser = Features.all.single { it.topic == "browser" }
    private val cookies = CookieManager.getInstance()

    @After fun stop() { SpaceControls.close(); cookies.removeAllCookies(null) }

    /** Runs it beside Android's main thread, which the test stands in for; returns what it threw. */
    private fun forget(stepMs: Long = 10): Throwable? {
        var failed: Throwable? = null
        val work = thread { failed = runCatching { runBlocking { browser.forgetOwner(RuntimeEnvironment.getApplication(), FakeHome()) } }.exceptionOrNull() }
        val end = System.nanoTime() + 20_000_000_000L
        while (work.isAlive && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(stepMs, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertFalse("it came to an end", work.isAlive)
        return failed
    }

    @Test fun theOpenPageAndEverySignInGo() {
        for (site in listOf("https://muse.ai", "https://example.com")) cookies.setCookie(site, "session=theirs")
        SpaceControls.show()
        assertTrue(cookies.hasCookies())
        assertNull(forget())
        assertNull("nothing of theirs on the screen", SpaceControls.open.value)
        assertFalse(cookies.hasCookies())
        assertEquals(emptyList<String>(), listOf("https://muse.ai", "https://example.com").mapNotNull { cookies.getCookie(it) })
    }
}
