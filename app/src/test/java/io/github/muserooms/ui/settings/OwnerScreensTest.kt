package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.view.View
import io.github.muserooms.FakeControls
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.phone.recording.RecordAsk
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import io.github.muserooms.wake.WakeAsk
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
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

/** The settings and the passcode pad together, as the owner opens and leaves them. */
@RunWith(RobolectricTestRunner::class)
class OwnerScreensTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val controls = FakeControls(homeState)
    private val pin = OwnerPin.of(screen.activity)
    private val told = mutableListOf<String>()
    private val host = object : OwnerHost {
        override fun touched() = Unit
        override fun wake() { told += "wake" }
        override fun closePage() { told += "close page" }
        override fun message(text: String) { told += text }
        override fun changed() { told += "changed" }
    }
    private val owners = OwnerScreens(screen.activity, screen.root, screen.geo, scope, controls.all, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, host)

    init {
        screen.show(owners.overlay)
        owners.overlay.visibility = View.GONE
    }

    @After
    fun done() {
        OwnerAsk.callTarget = null
        owners.release()
        scope.cancel()
    }

    private fun enter(digits: String) { digits.forEach { screen.tap(it.toString()) }; screen.tap("OK") }

    @Test
    fun `without a PIN the settings open at once, and the room is told`() {
        owners.openSettings()
        assertTrue(owners.settingsOpen)
        assertTrue(owners.cover)
        assertEquals(listOf("changed"), told)
    }

    @Test
    fun `with a PIN they open once it is entered`() {
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        assertTrue(owners.pinOpen)
        assertFalse(owners.settingsOpen)
        enter("1234")
        assertFalse(owners.pinOpen)
        assertTrue(owners.settingsOpen)
    }

    @Test
    fun `the update and the wake word open at their place, behind the PIN too`() {
        owners.openUpdate()
        screen.settle()
        assertTrue(screen.texts().toString(), "アップデート" in screen.texts().toString())
        owners.closeSettings()
        pin.set("1234")
        owners.openWakeWord()
        screen.settle()
        assertFalse(owners.settingsOpen)
        enter("1234")
        assertTrue(owners.settingsOpen)
        assertFalse("アップデート" in screen.texts().toString())
        assertTrue(screen.texts().toString(), screen.activity.getString(R.string.settings_row_chat) in screen.texts())
    }

    @Test
    fun `a call Muse is asked to make is answered aloud, and wakes the screen`() {
        owners.follow()
        screen.settle()
        told.clear()
        scope.launch { controls.callOut.sample(PreviewSamples.of(Locale.JAPAN)) }
        screen.settle()
        assertEquals(listOf("wake", "close page", "changed"), told)
        OwnerAsk.callTarget!!(true)
        screen.settle()
        assertNull("answered", controls.callOut.card.value)
        assertNull(OwnerAsk.callTarget)
    }

    /** Nobody could press the card under them, and the question would run out. */
    @Test
    fun `the question whether to call somebody is not covered by what the owner had open`() {
        owners.follow()
        owners.openSettings()
        pin.set("1234")
        owners.gate.unlocked = false
        owners.gate.withOwner {}
        screen.settle()
        assertTrue(owners.settingsOpen && owners.pinOpen)
        scope.launch { controls.callOut.sample(PreviewSamples.of(Locale.JAPAN)) }
        screen.settle()
        assertFalse(owners.cover)
        assertNotNull("still asked", controls.callOut.card.value)
        OwnerAsk.callTarget!!(false)
        screen.settle()
    }

    @Test
    fun `with a PIN a yes said aloud makes no call, a no counts`() {
        pin.set("1234")
        owners.follow()
        scope.launch { controls.callOut.sample(PreviewSamples.of(Locale.JAPAN)) }
        screen.settle()
        OwnerAsk.callTarget!!(true)
        screen.settle()
        assertNotNull("still asked", controls.callOut.card.value)
        OwnerAsk.callTarget!!(false)
        screen.settle()
        assertNull(controls.callOut.card.value)
    }

    @Test
    fun `what Muse wants to read is asked, and goes with its question`() {
        owners.follow()
        val asking = scope.launch { runCatching { MuseReadGate.pass(MuseReads.NOTICES) } }
        screen.settle()
        assertTrue(owners.cover)
        assertTrue("wake" in told)
        assertTrue(screen.activity.getString(R.string.dialog_muse_reads_title) in screen.texts())
        asking.cancel()
        screen.settle()
        assertNull(screen.dialog)
        assertFalse(owners.cover)
    }

    @Test
    fun `recording calls is turned on for Muse only with a press`() {
        owners.follow()
        val set = mutableListOf<Boolean>()
        scope.launch { RecordAsk.set(on = true, isOn = false) { set += it } }
        screen.settle()
        assertTrue(set.isEmpty())
        screen.tap(screen.activity.getString(R.string.dialog_record_calls_on))
        assertEquals(listOf(true), set)
        assertTrue("not a switch of its own", controls.asked.isEmpty())
        assertNull(screen.dialog)
    }

    @Test
    fun `the voice goes to Muse only with a press, and a call that comes in is no answer`() {
        owners.follow()
        val answers = mutableListOf<Boolean?>()
        fun ask() { scope.launch { answers += WakeAsk.ask(WakeAsk.What.SEND, "ねえミューズ", 40_000L) }; screen.settle() }
        ask()
        screen.tap(screen.activity.getString(R.string.wake_send_yes))
        ask()
        screen.tap(screen.activity.getString(R.string.dialog_cancel))
        ask()
        owners.closeAll()
        screen.settle()
        assertEquals(listOf(true, false, null), answers)
    }

    @Test
    fun `leaving the settings locks them again`() {
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        enter("1234")
        assertTrue(owners.gate.unlocked)
        owners.closeSettings()
        assertFalse(owners.gate.unlocked)
        owners.openSettings()
        screen.settle()
        assertTrue("asked anew", owners.pinOpen)
    }

    /** They also go when a conversation begins or the pairing is lost. */
    @Test
    fun `settings hidden by the screen are locked with the next render`() {
        owners.openSettings()
        owners.hideSettings()
        owners.render(controls.state.value)
        assertFalse(owners.gate.unlocked)
    }

    @Test
    fun `an incoming call clears everything off its card`() {
        owners.openSettings()
        owners.closeAll()
        assertFalse(owners.cover)
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        owners.closeAll()
        screen.settle()
        assertFalse(owners.cover)
    }

    @Test
    fun `a conversation takes the PIN pad away, and the settings stay shut`() {
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        owners.conversationBegins()
        screen.settle()
        assertFalse(owners.pinOpen)
        assertFalse(owners.settingsOpen)
    }
}
