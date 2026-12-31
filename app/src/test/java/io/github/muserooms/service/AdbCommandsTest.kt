package io.github.muserooms.service

import android.app.Application
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.audio.MicLoan
import io.github.muserooms.phone.CallOut
import io.github.muserooms.phone.EchoPhone
import io.github.muserooms.phone.OwnerPhone
import io.github.muserooms.phone.calls.HandsFreeState
import io.github.muserooms.state.CallFace
import io.github.muserooms.ui.WholeApp
import io.github.muserooms.ui.placeForTheApp
import io.github.muserooms.wake.MicTap
import io.github.muserooms.wake.WakeAsk
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

/** What a computer can try over ADB on the running app: the phone's calls, Muse's questions, and the wake word. */
@RunWith(WholeApp::class)
class AdbCommandsTest {
    private val app: Application = placeForTheApp()
    private val adb = Adb(app)
    private val phone = MuseRoomsRuntime::class.java.getDeclaredField("phone").apply { isAccessible = true }.get(MuseRoomsRuntime) as OwnerPhone

    private val echo = OwnerPhone::class.java.getDeclaredField("echo").apply { isAccessible = true }

    @After
    fun done() {
        echo.set(phone, null)
        MuseRoomsRuntime.applyUiPreview("reset")
        adb.end()
    }

    /** A device that can carry the sound of the phone's calls, with no phone near. */
    private fun withCallSound(onMute: (Boolean) -> Unit) {
        // The app starts with the first thing it is asked, and looks at its device then.
        adb("WAKE_WORD")
        echo.set(phone, EchoPhone::class.java.declaredConstructors.single { it.parameterCount == 7 }.apply { isAccessible = true }.newInstance(
            app, MicLoan(), { null as String? }, { _: HandsFreeState, off: Boolean -> onMute(off) }, { null }, { false }, { null }))
    }

    private fun logged(tag: String, text: String) = ShadowLog.getLogsForTag(tag).any { text in it.msg }

    @Test
    fun `the buttons of a call can be pressed from a computer`() {
        val muted = mutableListOf<Boolean>()
        withCallSound { muted += it }
        // Without a phone each is only written down.
        for (op in listOf("answer", "decline", "hang_up", "to_phone", "here", "renew_music", "sound_off")) assertEquals(op, 0 to "OK", adb("PHONE") { putExtra("op", op) })
        muted.clear()
        adb("PHONE") { putExtra("op", "mute") }; adb("PHONE") { putExtra("op", "unmute") }
        assertEquals(listOf(true, false), muted)
        assertEquals(1 to "ERROR: op", adb("PHONE") { putExtra("op", "sing") })
        adb("PHONE") { putExtra("op", "signal"); putExtra("seconds", 1) }
        adb.until { logged("MuseRoomsSignal", "phone signal none") }
        adb("PHONE") { putExtra("op", "call"); putExtra("to", "Hanako") }
        adb.until { logged("MuseRooms", "Test call out: ") }
        assertFalse("nobody is called without a phone", logged("MuseRooms", "Test call out: calling"))
    }

    @Test
    fun `the question before a call can be looked at, with a made-up person`() {
        withCallSound { }
        assertEquals(0 to "OK", adb("PHONE") { putExtra("op", "call_sample") })
        adb.until { CallOut.card.value != null }
        CallOut.card.value!!.answer(false)
        adb.until { CallOut.card.value == null }
    }

    @Test
    fun `a call answered on the phone leaves the screen`() {
        adb("TEST_INCOMING_CALL") { putExtra("caller", "Hanako") }
        assertTrue(MuseRoomsRuntime.state.value.callFace is CallFace.Ringing)
        adb("TEST_INCOMING_CALL") { putExtra("op", "talk") }
        assertNull(MuseRoomsRuntime.state.value.callFace)
        adb("TEST_INCOMING_CALL") { putExtra("op", "stop") }
    }

    /** Each is what Muse asks for; the owner answers on the screen or aloud. */
    @Test
    fun `Muse's requests to read can be tried, and answered`() {
        fun asks(answer: String, extra: android.content.Intent.() -> Unit) {
            ShadowLog.clear()
            assertEquals(0 to "OK: muse reads", adb("TEST_MUSE_READS", extras = extra))
            adb.until { MuseReadGate.question.value != null || logged("MuseRooms", "Test Muse reads: ") }
            // As the card on the screen does.
            OwnerAsk.voiceTarget = { MuseReadGate.question.value?.answer(it) }
            adb("TEST_MUSE_READS") { putExtra("answer", answer) }
            adb.until { logged("MuseRooms", "Test Muse reads: ") }
            OwnerAsk.voiceTarget = null
        }
        asks("deny") { putExtra("sensors", "light") }
        asks("deny") { putExtra("sensors", "light_log") }
        asks("deny") { putExtra("sensors", "nearby") }
        asks("deny") { putExtra("sensors", "nearby_log") }
        asks("deny") { putExtra("calls", true) }
        asks("deny") { putExtra("query", "Hanako") }
        assertFalse(logged("MuseRooms", "allowed"))
        asks("once") { }
        assertTrue(logged("MuseRooms", "Test Muse reads: allowed, 0 found"))
        assertEquals("an answer to nothing", 0 to "OK: muse reads", adb("TEST_MUSE_READS") { putExtra("answer", "always") })
    }

    @Test
    fun `what the microphone gave can be written down and tried`() {
        MicTap.push(ByteArray(960))
        assertEquals(0 to "OK: 960 bytes", adb("MIC_TAP"))
        assertEquals(1_004, File(app.cacheDir, "mic.wav").length())
        // The detector is made of native parts, which are only on the device.
        assertTrue(adb("WAKE_TEST").second!!.let { it.startsWith("OK: hits=0") || it.startsWith("ERROR") })
        assertTrue(adb("WAKE_TEST") { putExtra("file", "../../nothing.wav") }.second!!.startsWith("ERROR"))
        File(app.cacheDir, "mic.wav").delete()
    }

    @Test
    fun `the wake word can be asked for and put back`() {
        assertEquals(0, adb("WAKE_WORD").first)
        assertEquals(0 to "OK", adb("WAKE_WORD") { putExtra("op", "hey_muse") })
        assertEquals(0 to "OK", adb("WAKE_WORD") { putExtra("op", "delete") })
        val model = File(app.filesDir, "wake.mrwake").apply { parentFile!!.mkdirs(); writeText("not a model") }
        assertEquals(1, adb("WAKE_WORD") { putExtra("op", "install") }.first)
        assertFalse("nothing stays behind", model.exists())
        // The question shows, and the owner presses no.
        for ((what, shown) in mapOf("use" to WakeAsk.What.USE, "send" to WakeAsk.What.SEND)) {
            var asked: WakeAsk.What? = null
            val answer = adb("WAKE_WORD", meanwhile = { WakeAsk.question.value?.let { asked = it.what; it.answer(false) } }) {
                putExtra("op", "ask"); putExtra("what", what); putExtra("phrase", "Hello Muse")
            }
            assertEquals(0 to "OK: false", answer)
            assertEquals(shown, asked)
        }
    }
}
