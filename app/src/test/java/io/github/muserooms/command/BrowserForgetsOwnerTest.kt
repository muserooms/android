package io.github.muserooms.command

import android.app.Activity
import android.os.Looper
import android.webkit.CookieManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What the browser keeps belongs to the owner: a page that is still fading out could store it again. */
@RunWith(RobolectricTestRunner::class)
class BrowserForgetsOwnerTest {
    @Test
    fun `the sign-ins go once the page is gone`() {
        val context = Robolectric.buildActivity(Activity::class.java).get()
        val cookies = CookieManager.getInstance().apply { setCookie("https://example.com", "session=1") }
        val home = FakeHome()
        home.pages.show()
        val browser = Features.of(home).all.single { it.topic == "browser" }
        val job = CoroutineScope(Dispatchers.Main).launch { browser.forgetOwner(context) }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("the page fades out first", cookies.hasCookies())
        assertNull(home.pages.open.value)
        for (i in 1..200) if (!job.isCompleted) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)) }
        assertTrue(job.isCompleted)
        assertFalse(cookies.hasCookies())
    }
}
