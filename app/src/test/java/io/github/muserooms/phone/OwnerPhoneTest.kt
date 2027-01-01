package io.github.muserooms.phone

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.os.Looper
import io.github.muserooms.FakePrefs
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.MicLoan
import io.github.muserooms.base.EndReason
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.toNotice
import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import io.github.muserooms.voice.DeafEar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The parts of the owner's phone together, on an Echo Show that is not set up to take its calls. */
@RunWith(RobolectricTestRunner::class)
class OwnerPhoneTest {
    private val bluetooth = FakeBluetooth()
    private val music = bluetooth.profile(FakeBluetooth.MUSIC, FakeBluetooth.Profile())
    private val phoneDevice = bluetooth.device(PHONE, "Test phone")
    private val prefs = FakePrefs()
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val told = mutableListOf<String>()
    private val room = object : OwnerPhone.Room {
        override var inTalk = false
        override fun startTalk() = false
        override fun openWakeWord() = DeafEar
        override fun stopRecordingVoice() = Unit
        override fun hangUp(reason: EndReason, expectedCall: Long?) { told += reason.code; inTalk = false }
        override fun stopVoice() { told += "voice stops" }
    }
    private val notices = PhoneNotices({ bluetooth.app }) { null }
    private val phone = OwnerPhone(scope, state, { bluetooth.app }, { prefs }, MicLoan(), CallVolume({ bluetooth.app }), notices, FakePlayer(phone = false), room)

    @After
    fun done() = scope.cancel()

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS)
    private fun start() { phone.start(bluetooth.app); settle() }
    private fun link(device: BluetoothDevice, on: Boolean) {
        bluetooth.app.sendBroadcast(Intent("android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED")
            .putExtra(BluetoothDevice.EXTRA_DEVICE, device)
            .putExtra(BluetoothProfile.EXTRA_STATE, if (on) BluetoothProfile.STATE_CONNECTED else BluetoothProfile.STATE_DISCONNECTED))
        settle()
    }
    private fun choose() = phone.chosen.choose(BondedPhone(PHONE, "Test phone"))

    @Test
    fun `the phone the owner set is known by its connection, no other one`() {
        start()
        assertTrue(phone.started)
        choose()
        link(bluetooth.device("AA:BB:CC:DD:EE:02"), on = true)
        assertFalse(phone.connected)
        link(phoneDevice, on = true)
        assertTrue(phone.connected && state.value.phoneConnected)
        assertEquals("Test phone", state.value.phoneName)
    }

    @Test
    fun `where talk needs the phone, its going ends the conversation`() {
        start()
        choose()
        phone.chosen.setRequired(true)
        link(phoneDevice, on = true)
        assertFalse(phone.chosen.blocksTalk)
        room.inTalk = true
        link(phoneDevice, on = false)
        assertTrue(phone.chosen.blocksTalk)
        assertEquals(listOf("phone_away"), told)
    }

    /** They are the owner's: nobody else in the room reads them once the owner has left. */
    @Test
    fun `its notices leave the screen with it`() {
        start()
        choose()
        link(phoneDevice, on = true)
        notices.sample(PhoneNotice(1, "com.example.mail", "Mail", "Sample", "Hello").toNotice())
        assertEquals(1, notices.shown.value.size)
        link(phoneDevice, on = false)
        assertTrue(notices.shown.value.isEmpty())
    }

    /** The calling app's own notice comes just before the ring; the call has the screen. */
    @Test
    fun `a notice that comes with a call makes room for it`() {
        start()
        notices.sample(PhoneNotice(1, "com.example.phone", "Phone", "Sample", "Incoming call").toNotice())
        assertEquals(1, notices.shown.value.size)
        phone.onNoticedCalls(PhoneCalls(ringing = PhoneCaller("Sample", "", "")))
        settle()
        assertTrue(notices.shown.value.isEmpty())
    }

    @Test
    fun `whether its notices are wanted is there after a restart`() {
        start()
        val usual = notices.wanted()
        notices.setEnabled(!usual)
        val later = PhoneNotices({ bluetooth.app }) { null }
        assertEquals("not read yet", usual, later.wanted())
        OwnerPhone(scope, state, { bluetooth.app }, { prefs }, MicLoan(), CallVolume({ bluetooth.app }), later, FakePlayer(phone = false), room).start(bluetooth.app)
        assertEquals(!usual, later.wanted())
    }

    @Test
    fun `a call the iPhone tells of comes before Muse`() {
        start()
        room.inTalk = true
        phone.onNoticedCalls(PhoneCalls(ringing = PhoneCaller("Sample", "", "")))
        settle()
        assertEquals("Sample", state.value.phoneCalls.ringing?.name)
        assertTrue(phone.calls.ownerOnPhone)
        assertEquals(listOf("phone_ringing", "voice stops"), told)
        phone.onNoticedCalls(PhoneCalls())
        settle()
        assertFalse(phone.calls.ownerOnPhone)
    }

    /** Muse asked to call somebody and the owner said yes: the card waits for the phone to begin. */
    private fun sayYes() {
        scope.launch { phone.callOut.call(MuseReadGate(), bluetooth.app, "090-0000-0001", FakeAskedPhone()) }
        // Whom it is is looked up off the main thread.
        val end = System.nanoTime() + 5_000_000_000L
        while (phone.callOut.card.value == null && System.nanoTime() < end) { settle(); Thread.sleep(2) }
        phone.callOut.card.value!!.answer(true)
        settle()
        assertTrue(phone.callOut.card.value!!.placing)
    }

    @Test
    fun `the phone's own call takes the place of the card that waits for it`() {
        start()
        sayYes()
        phone.onNoticedCalls(PhoneCalls(ringing = PhoneCaller("Sample", "", "")))
        settle()
        assertNull(phone.callOut.card.value)
    }

    @Test
    fun `a card whose call never begins goes by itself`() {
        start()
        sayYes()
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
        assertNotNull(phone.callOut.card.value)
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
        assertNull(phone.callOut.card.value)
    }

    @Test
    fun `what the owner chose is there after a restart`() {
        music.up += phoneDevice
        choose()
        phone.chosen.setRequired(true)
        phone.recordCalls(true)
        state.value = MuseRoomsUiState(isPaired = true)
        val again = OwnerPhone(scope, state, { bluetooth.app }, { prefs }, MicLoan(), CallVolume({ bluetooth.app }), notices, FakePlayer(phone = false), room)
        again.start(bluetooth.app)
        settle()
        assertEquals(PHONE, again.address)
        assertTrue("found connected already", again.connected)
        assertTrue(state.value.phoneRequired && again.recordsCalls)
    }

    @Test
    fun `without the set-up for calls none is made here, and Muse is told why`() {
        start()
        assertNull(phone.echo)
        assertEquals("This Echo Show is not set up for phone calls.", phone.outProblem())
        assertFalse("only a system app may ask the phone to connect", phone.canReach())
        assertTrue(phone.bonded().isEmpty())
    }

    private companion object { const val PHONE = "AA:BB:CC:DD:EE:01" }
}
