package io.github.muserooms.admin

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import io.github.muserooms.service.MuseRoomsRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** What ADB is answered: 0 and what happened, or 1 and why not. */
@RunWith(RobolectricTestRunner::class)
class AdminMuseCommandsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = MUSE_ADMIN.getValue(intent.action!!).run(this, context, intent)
    }.also { r -> app.registerReceiver(r, IntentFilter().apply { MUSE_ADMIN.keys.forEach(::addAction) }) }

    @After
    fun done() { app.unregisterReceiver(receiver); MuseRoomsRuntime.pages.close() }

    private fun send(action: String, extras: Intent.() -> Unit = {}): Pair<Int, String?> {
        var answer: Pair<Int, String?>? = null
        val end = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { answer = resultCode to resultData } }
        app.sendOrderedBroadcast(Intent("io.github.muserooms.$action").setPackage(app.packageName).apply(extras), null, end, null, Activity.RESULT_FIRST_USER + 5, null, null)
        // Some are answered from another thread.
        val until = System.nanoTime() + 10_000_000_000L
        while (answer == null) { check(System.nanoTime() < until) { "no answer" }; shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
        return answer!!
    }

    @Test
    fun `the browser opens a page and closes`() {
        assertEquals(0 to "OK: https://example.com", send("ACTION_OPEN_MUSE") { putExtra("url", "example.com") })
        assertEquals("https://example.com", MuseRoomsRuntime.pages.open.value?.url)
        assertEquals(1 to "ERROR: http(s) pages only", send("ACTION_OPEN_MUSE") { putExtra("url", "file:///data") })
        assertEquals(0 to "OK: closed", send("ACTION_OPEN_MUSE") { putExtra("close", true) })
        assertNull(MuseRoomsRuntime.pages.open.value)
    }

    @Test
    fun `Muse's hands on a page are refused with a reason while none is open`() {
        for (op in listOf("read", "back", "dance")) {
            val (code, answer) = send("ACTION_BROWSER") { putExtra("op", op) }
            assertEquals(op, 1, code)
            assertTrue(answer, answer!!.startsWith("ERROR: "))
        }
        assertEquals(1, send("ACTION_BROWSER") { putExtra("op", "click"); putExtra("id", "not a number") }.first)
    }

    @Test
    fun `what is not there is said by its name`() {
        assertEquals(1 to "ERROR: no widget named rain", send("ACTION_SHOW_WIDGET") { putExtra("name", "rain") })
        assertEquals(1 to "ERROR: no action named dance", send("ACTION_SCENE_ACTION") { putExtra("name", "dance") })
        assertEquals(1 to "ERROR: no such notice", send("ACTION_SEND_NOTICE") { putExtra("name", "news") })
    }
}
