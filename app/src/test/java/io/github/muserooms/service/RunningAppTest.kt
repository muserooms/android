package io.github.muserooms.service

import android.app.Application
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import io.github.muserooms.admin.ADMIN_COMMANDS
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallPhase
import io.github.muserooms.ui.MainActivity
import io.github.muserooms.ui.WholeApp
import io.github.muserooms.ui.placeForTheApp
import java.io.FileDescriptor
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** The app without its screen: its service, the start with the device, and a computer that asks over ADB. */
@RunWith(WholeApp::class)
class RunningAppTest {
    private val app: Application = placeForTheApp()
    private val receiver = AdminCommandReceiver().also { r -> app.registerReceiver(r, IntentFilter().apply { ADMIN_COMMANDS.keys.forEach(::addAction) }) }
    private val controls = runtimeControls()
    private val state get() = MuseRoomsRuntime.state.value

    @After
    fun done() {
        MuseRoomsRuntime.applyUiPreview("reset")
        app.unregisterReceiver(receiver)
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    /** What ADB prints: 0 and what happened, or 1 and why not. */
    private fun adb(action: String, extras: Intent.() -> Unit = {}): Pair<Int, String?> {
        var answer: Pair<Int, String?>? = null
        val end = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { answer = resultCode to resultData } }
        app.sendOrderedBroadcast(Intent("io.github.muserooms.ACTION_$action").setPackage(app.packageName).apply(extras), null, end, null, 7, null, null)
        val until = System.nanoTime() + 10_000_000_000L
        while (answer == null) { check(System.nanoTime() < until) { "no answer" }; settle(); Thread.sleep(5) }
        return answer!!
    }

    @Test
    fun `the service stays, with a notification that opens the app`() {
        val running = Robolectric.buildService(MuseRoomsService::class.java).create().startCommand(0, 1)
        val shown = shadowOf(running.get()).lastForegroundNotification
        assertEquals(MainActivity::class.java.name, shadowOf(shown.contentIntent).savedIntent.component!!.className)
        assertEquals(MuseRoomsService.CHANNEL_ID, shown.channelId)
        assertTrue(app.getSystemService(NotificationManager::class.java).notificationChannels.any { it.id == MuseRoomsService.CHANNEL_ID })
        // For dumpsys: it must never fail, whatever is missing.
        val text = StringWriter()
        MuseRoomsService::class.java.getDeclaredMethod("dump", FileDescriptor::class.java, PrintWriter::class.java, Array<String>::class.java)
            .apply { isAccessible = true }.invoke(running.get(), FileDescriptor(), PrintWriter(text), emptyArray<String>())
        running.destroy()
    }

    @Test
    fun `after the device's start and after an update it opens by itself`() {
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            BootReceiver().onReceive(app, Intent(action))
            assertEquals(MuseRoomsService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
            assertEquals(MainActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
        }
        BootReceiver().onReceive(app, Intent("another"))
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun `without a token and a pairing nothing starts, and ADB is told`() {
        assertEquals(1, adb("SET_TOKEN") { putExtra("token", "not a token") }.first)
        assertEquals(1 to "ERROR: invalid thread_id or call unavailable", adb("START_CALL"))
        assertEquals(1, adb("START_CALL") { putExtra("thread_id", " ") }.first)
        assertEquals(0 to "OK: hangup", adb("HANGUP"))
        assertEquals(0 to "OK: stopped", adb("STOP_PAIRING"))
        assertFalse(state.isPaired)
    }

    @Test
    fun `the screen hears of what the settings choose`() {
        val video = state.videoCallEnabled
        controls.talk.toggleVideo()
        assertEquals(!video, state.videoCallEnabled)
        controls.talk.toggleVideo()
        // Three lengths; anything else is the nearest.
        controls.talk.setSilenceLength(9)
        assertEquals(2, state.silenceLength)
        controls.talk.setSilenceLength(0)
        assertEquals(0, state.silenceLength)
        controls.wake.setSensitivity(WakeSensitivity.HIGH)
        assertEquals(WakeSensitivity.HIGH, state.wakeSensitivity)
        controls.wake.setSensitivity(WakeSensitivity.DEFAULT)
        controls.pairing.openSetupStep(2)
        assertEquals(2, state.setupOverrideStep)
        controls.pairing.openSetupStep(null)
        assertNull(controls.phone.address)
        assertTrue(controls.phone.bonded().isEmpty())
        assertNull(controls.phone.echo)
        assertTrue(controls.pairing.setToken("not a token").isFailure)
        controls.talk.hangUp()
        assertEquals(CallPhase.IDLE, state.callPhase)
    }

    @Test
    fun `without Bluetooth and a network the computer is told, too`() {
        assertEquals(1, adb("START_PAIRING").first)
        assertFalse(state.pairingWindowOpen)
        controls.pairing.openSetupStep(null)
        val network = HttpsFiles.connect
        HttpsFiles.connect = { throw IOException("no network") }
        try {
            val (code, answer) = adb("CHECK_UPDATE")
            assertEquals(answer, 1, code)
            assertTrue(answer, answer!!.startsWith("ERROR"))
        } finally { HttpsFiles.connect = network }
    }

    @Test
    fun `a call can be tried without a phone`() {
        assertEquals(0, adb("TEST_INCOMING_CALL") { putExtra("caller", "Hanako"); putExtra("number", "090-0000-0001") }.first)
        assertEquals("Hanako", (state.callFace as CallFace.Ringing).caller.name)
        adb("TEST_INCOMING_CALL") { putExtra("op", "stop") }
        assertFalse(state.callFace is CallFace.Ringing)
        // This device cannot carry the sound of a call.
        assertEquals(1 to "ERROR: no callaudio", adb("PHONE") { putExtra("op", "answer") })
    }

    @Test
    fun `a notice can be tried without a phone`() {
        adb("TEST_NOTICE") { putExtra("name", "Chat"); putExtra("title", "Hanako"); putExtra("message", "Hello") }
        settle()
        val notice = PhoneNotices.shown.value.single()
        assertEquals("Hanako", notice.title)
        PhoneNotices.remove(notice.uid)
    }

    @Test
    fun `the recordings and the wake word answer, and unknown words are refused`() {
        assertTrue(adb("VOICE") { putExtra("op", "list") }.second!!.startsWith("OK"))
        assertEquals(0 to "OK", adb("VOICE") { putExtra("op", "cancel") })
        assertEquals(1 to "ERROR: unknown op", adb("VOICE") { putExtra("op", "sing") })
        assertEquals(1 to "ERROR: unknown op", adb("WAKE_WORD") { putExtra("op", "sing") })
        assertEquals(1 to "ERROR: no learned word", adb("WAKE_WORD") { putExtra("op", "own") })
        assertEquals(0 to "OK: settings PIN removed", adb("RESET_PIN"))
        assertEquals(0 to "OK: preview=clock", adb("PREVIEW_UI") { putExtra("mode", "clock") })
        assertEquals("Muse", state.museName)
    }
}
