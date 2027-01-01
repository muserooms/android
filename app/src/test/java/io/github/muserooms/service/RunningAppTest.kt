package io.github.muserooms.service

import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.provider.Settings
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.audio.VoiceOutput
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.command.FeatureHome
import io.github.muserooms.device.DeviceProfile
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.notice.iphone.toNotice
import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.sensor.LightCommands
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.talk.CallTalk
import io.github.muserooms.ui.MainActivity
import io.github.muserooms.ui.WholeApp
import io.github.muserooms.ui.placeForTheApp
import io.github.muserooms.update.saved
import io.github.muserooms.update.waits
import java.io.File
import java.io.FileDescriptor
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** The app without its screen: its service, the start with the device, and a computer that asks over ADB. */
@RunWith(WholeApp::class)
class RunningAppTest {
    private val app: Application = placeForTheApp()
    private val adb = Adb(app)
    private val controls = runtimeControls()
    private val state get() = MuseRoomsRuntime.state.value

    @After
    fun done() {
        MuseRoomsRuntime.applyUiPreview("reset")
        adb.end()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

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
    fun `in another language the notification is made anew`() {
        val running = Robolectric.buildService(MuseRoomsService::class.java).create().startCommand(0, 1)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java))
        val before = shown.allNotifications.size
        running.get().onConfigurationChanged(app.resources.configuration)
        assertTrue(shown.allNotifications.size >= maxOf(before, 1))
        assertNull("nobody binds to it", running.get().onBind(null))
        running.destroy()
    }

    /** Her message comes twice: into the conversation, and as the iPhone's notice of it. */
    @Test
    fun `a notice of what the conversation shows does not come up`() {
        val notices = MuseRoomsRuntime.phoneNotices
        MuseRoomsRuntime.applyUiPreview("conversation")
        fun come(uid: Int, text: String) = notices.add(PhoneNotice(uid, "com.facebook.hatch", "Muse", "Muse", text, text).toNotice())
        val said = state.transcriptText.split("\n\n").last { !it.startsWith(USER_LINE) }
        come(1, said)
        come(2, "Your parcel is at the door")
        shadowOf(Looper.getMainLooper()).idleFor(7, TimeUnit.SECONDS)
        assertEquals(listOf("2"), notices.shown.value.map { it.id.key })
        notices.remove(iPhoneNoticeId(2))
        // Both were kept for Muse, too.
        runBlocking { notices.forgetOwner() }
    }

    /** On an Echo Show, where Muse's voice has a volume of its own. */
    @Test
    fun `the phone's music goes down while a conversation is on`() {
        adb("WAKE_WORD")
        fun canCall(yes: Boolean) { shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, yes); VoiceOutput.choose(app) }
        val could = app.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        canCall(false)
        // No phone call has the speaker, as one tried before may have left it.
        MuseRoomsRuntime.volume.mutedForPhone = false
        MuseRoomsRuntime.volume.setMusicIndex(10)
        MuseRoomsRuntime.applyUiPreview("conversation")
        // Who follows the conversation has seen that it is on: then the screen does not rest.
        MuseRoomsRuntime.setResting(true)
        adb.until { !state.resting }
        assertFalse(MuseRoomsRuntime.volume.ducked)
        MuseRoomsRuntime.music.previewForUi(PreviewSamples.of(Locale.JAPANESE))
        adb.until { MuseRoomsRuntime.volume.ducked }
        MuseRoomsRuntime.applyUiPreview("reset")
        adb.until { !MuseRoomsRuntime.volume.ducked }
        canCall(could)
    }

    /** One made there shows at once, beside it. */
    @Test
    fun `a widget knows that a conversation is on`() {
        adb("WAKE_WORD")
        assertFalse(MuseRoomsRuntime.widgets.inCall())
        MuseRoomsRuntime.applyUiPreview("conversation")
        assertTrue(MuseRoomsRuntime.widgets.inCall())
    }

    /** Else what Muse does would not show, and what the owner chooses would not reach Muse. */
    @Test
    fun `Muse's commands and the screens work on the same things`() {
        val home = MuseRoomsRuntime::class.java.getDeclaredField("featureHome").apply { isAccessible = true }.get(MuseRoomsRuntime) as FeatureHome
        assertSame(controls.volume, home.volume)
        assertSame(controls.widgets, home.widgets)
        assertSame(controls.scheduled, home.scheduled)
        assertSame(controls.notices, home.notices)
        assertSame(controls.quickActions, home.quickActions)
        assertSame(controls.sensors, home.sensors)
        assertSame(controls.pages, home.pages)
        assertSame(controls.scene, home.scene)
        assertSame(controls.readGate, home.readGate)
        assertSame(controls.phone.callOut, home.phone.callOut)
    }

    /** "はい" in the conversation is for the card the screen shows. */
    @Test
    fun `what is said in a conversation answers the question on the screen`() {
        val words = MuseRoomsRuntime::class.java.getDeclaredMethod("callWords").apply { isAccessible = true }.invoke(MuseRoomsRuntime) as CallTalk.Words
        val heard = mutableListOf<Boolean>()
        assertFalse(words.answerQuestion("はい"))
        controls.ownerAsk.callTarget = OwnerAsk.Spoken(false, { true }) { heard += it }
        try {
            adb.until { words.answerQuestion("いいえ") }
            settle()
            assertEquals(listOf(false), heard)
        } finally { controls.ownerAsk.callTarget = null }
    }

    /** Off deletes it, too. */
    @Test
    fun `the log of the light is kept only while the owner wants it`() {
        adb("WAKE_WORD")
        controls.readGate.setAlways(MuseReads.LIGHT, true)
        try {
            controls.sensors.setLogging(false)
            assertFalse(runBlocking { LightCommands(controls.sensors, controls.readGate).log() }.getBoolean("logging"))
            adb.until { !File(app.filesDir, Sensors.LOG_FILE).exists() }
            controls.sensors.setLogging(true)
            assertTrue(runBlocking { LightCommands(controls.sensors, controls.readGate).log() }.getBoolean("logging"))
            Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 51)
            assertEquals(20, runBlocking { LightCommands(controls.sensors, controls.readGate).now() }.getInt("screen_percent"))
            assertEquals(20, runBlocking { controls.sensors.now() }!!.screen)
            MuseRoomsRuntime.setResting(true)
            assertEquals(DeviceProfile.current.screen.restPercent, runBlocking { controls.sensors.now() }!!.screen)
            assertNull("no phone is set, so the owner is not looked for", runBlocking { controls.sensors.now() }!!.owner.ifEmpty { null })
        } finally { MuseRoomsRuntime.setResting(false); controls.readGate.setAlways(MuseReads.LIGHT, false) }
    }

    @Test
    fun `a build made here does not take an update`() {
        val answer = runBlocking { MuseRoomsRuntime.updateApp() }
        assertTrue(answer, !answer.startsWith("installing"))
        // In the background: it ends, sooner or later.
        controls.updateApp()
        adb.until { !MuseRoomsRuntime.updater.working.value }
    }

    /** It restarts the app, which would cut the conversation off. */
    @Test
    fun `an update waits while a conversation is on`() {
        adb("WAKE_WORD")
        assertFalse(MuseRoomsRuntime.updater.waits())
        MuseRoomsRuntime.applyUiPreview("conversation")
        assertTrue(MuseRoomsRuntime.updater.waits())
    }

    /** Only an updater that was started with the app has where to keep it. */
    @Test
    fun `the hour the owner chooses for updates is kept`() {
        adb("WAKE_WORD")
        val hour = MuseRoomsRuntime.updater.autoHour.value
        try {
            MuseRoomsRuntime.updater.setAutoHour(17)
            assertEquals(17, MuseRoomsRuntime.updater.saved()?.getInt("auto_hour", -1))
        } finally { MuseRoomsRuntime.updater.setAutoHour(hour) }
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
        // Back to the usual one: the next test's app keeps what is chosen here.
        controls.talk.setSilenceLength(1)
        controls.wake.setSensitivity(WakeSensitivity.HIGH)
        assertEquals(WakeSensitivity.HIGH, state.wakeSensitivity)
        controls.wake.setSensitivity(WakeSensitivity.DEFAULT)
        controls.pairing.openSetupStep(2)
        assertEquals(2, state.setupOverrideStep)
        controls.pairing.openSetupStep(null)
        assertNull(controls.phone.address)
        assertTrue(controls.phone.bonded().isEmpty())
        assertNull(controls.phone.line)
        assertTrue(controls.pairing.setToken("not a token").isFailure)
        controls.talk.hangUp()
        assertEquals(CallPhase.IDLE, state.callPhase)
    }

    @Test
    fun `the screen's buttons do nothing where there is nothing to do`() {
        val before = state
        controls.talk.answerMuse(); controls.talk.declineMuse(); controls.talk.closeFailure()
        controls.phone.talkToMuse()
        controls.pairing.stop()
        controls.wake.useOwn(false)
        adb.until { state == before }
        assertFalse("without Bluetooth", controls.phone.canReach())
        val refused = runBlocking { runCatching { controls.talk.changeChat("nobody", "Cooking", ChatAction.SELECT) }.exceptionOrNull() }
        assertEquals("unpaired", (refused as CommandFailure).code)
    }

    @Test
    fun `the chosen phone and what goes with it are kept`() {
        controls.phone.choose(BondedPhone("00:11:22:33:44:55", "Hanako's phone"))
        assertEquals("00:11:22:33:44:55", controls.phone.address)
        controls.phone.setRequired(true)
        assertTrue(state.phoneRequired)
        controls.phone.setRequired(false)
        assertFalse(state.phoneRequired)
        controls.phone.setAutoConnect(true); controls.phone.setAutoConnect(false)
        controls.phone.setRecordCalls(true); controls.phone.setRecordCalls(false)
        MuseRoomsRuntime.setPhone(null)
        assertNull(controls.phone.address)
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
        val notice = MuseRoomsRuntime.phoneNotices.shown.value.single()
        assertEquals("Hanako", notice.title)
        MuseRoomsRuntime.phoneNotices.remove(notice.id)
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
