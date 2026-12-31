package io.github.muserooms.admin

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import io.github.muserooms.ask.OwnerPin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The kiosk from ADB, on a device MuseRooms does not manage. */
@RunWith(RobolectricTestRunner::class)
class AdminKioskCommandsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = KIOSK_ADMIN.getValue(intent.action!!).run(this, context, intent)
    }.also { r -> app.registerReceiver(r, IntentFilter().apply { KIOSK_ADMIN.keys.forEach(::addAction) }) }

    @After
    fun done() = app.unregisterReceiver(receiver)

    private fun send(action: String): Pair<Int, String?> {
        var answer: Pair<Int, String?>? = null
        val end = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { answer = resultCode to resultData } }
        app.sendOrderedBroadcast(Intent("io.github.muserooms.$action").setPackage(app.packageName), null, end, null, Activity.RESULT_FIRST_USER + 5, null, null)
        shadowOf(Looper.getMainLooper()).idle()
        return answer!!
    }

    @Test
    fun `it is not called on where the device is not managed`() {
        for (action in listOf("ACTION_KIOSK_ON", "ACTION_KIOSK_OFF")) {
            val (code, answer) = send(action)
            assertEquals(action, 1, code)
            assertFalse(answer, answer!!.startsWith("OK"))
        }
        assertEquals("there is nothing to give up", 0 to "OK: not device owner", send("ACTION_KIOSK_REMOVE_OWNER"))
    }

    @Test
    fun `a forgotten passcode is taken off`() {
        OwnerPin.of(app).set("2580")
        assertTrue(OwnerPin.of(app).isSet)
        assertEquals(0 to "OK: settings PIN removed", send("ACTION_RESET_PIN"))
        assertFalse(OwnerPin.of(app).isSet)
    }
}
