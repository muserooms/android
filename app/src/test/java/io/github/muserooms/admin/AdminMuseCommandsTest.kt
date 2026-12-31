package io.github.muserooms.admin

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import io.github.muserooms.room.SpaceControls
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun done() { app.unregisterReceiver(receiver); SpaceControls.close() }

    private fun send(action: String, extras: Intent.() -> Unit = {}): Pair<Int, String?> {
        var answer: Pair<Int, String?>? = null
        val end = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { answer = resultCode to resultData } }
        app.sendOrderedBroadcast(Intent("io.github.muserooms.$action").setPackage(app.packageName).apply(extras), null, end, null, Activity.RESULT_FIRST_USER + 5, null, null)
        shadowOf(Looper.getMainLooper()).idle()
        return answer!!
    }

    @Test
    fun `the browser opens a page and closes`() {
        assertEquals(0 to "OK: https://example.com", send("ACTION_OPEN_MUSE") { putExtra("url", "example.com") })
        assertEquals("https://example.com", SpaceControls.open.value?.url)
        assertEquals(1 to "ERROR: http(s) pages only", send("ACTION_OPEN_MUSE") { putExtra("url", "file:///data") })
        assertEquals(0 to "OK: closed", send("ACTION_OPEN_MUSE") { putExtra("close", true) })
        assertNull(SpaceControls.open.value)
    }

    @Test
    fun `what is not there is said by its name`() {
        assertEquals(1 to "ERROR: no widget named rain", send("ACTION_SHOW_WIDGET") { putExtra("name", "rain") })
        assertEquals(1 to "ERROR: no action named dance", send("ACTION_SCENE_ACTION") { putExtra("name", "dance") })
        assertEquals(1 to "ERROR: no such notice", send("ACTION_SEND_NOTICE") { putExtra("name", "news") })
    }
}
