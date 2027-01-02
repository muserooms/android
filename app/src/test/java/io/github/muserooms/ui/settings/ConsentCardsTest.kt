package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.view.View
import io.github.muserooms.FakeControls
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.recording.RecordAsk
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import io.github.muserooms.wake.WakeAsk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What starts only with a press on the screen: only that press is a yes, and a card taken away is no answer. */
@RunWith(RobolectricTestRunner::class)
class ConsentCardsTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val controls = FakeControls(homeState)
    private val pin = OwnerPin.of(screen.activity)
    private val pad = PinPad(screen.activity, screen.root, screen.geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
    private val gate = OwnerGate(screen.activity, pin, pad, { controls.state.value }) {}
    private val cards = MuseCards(screen.activity, screen.geo.scale) {}
    private var asked = 0
    private val consents = ConsentCards(screen.activity, cards, gate, controls) { asked++ }

    @After
    fun done() = scope.cancel()

    /** The card for a question asked by [ask], and its answer once [act] is over. */
    private fun <T> answerTo(ask: suspend () -> T, show: () -> Unit, act: () -> Unit): T {
        val answer = scope.async(start = CoroutineStart.UNDISPATCHED) { runCatching { ask() } }
        show()
        screen.settle()
        act()
        screen.settle()
        assertTrue("answered", answer.isCompleted)
        return runBlocking { answer.await().getOrThrow() }
    }

    private fun wake(what: WakeAsk.What, act: () -> Unit): Boolean? =
        answerTo({ WakeAsk.ask(what, "ねえハナ", 60_000L) }, { consents.askWakeWord(WakeAsk.question.value) }, act)

    @Test
    fun `the recordings go to Muse only with the button`() {
        assertEquals(true, wake(WakeAsk.What.SEND) { screen.dialog!!.looksLike("wake-send"); screen.tap("送信") })
        assertEquals(false, wake(WakeAsk.What.SEND) { screen.tap("キャンセル") })
        assertEquals("the screen wakes for each", 2, asked)
        assertNull(screen.dialog)
    }

    /** A no deletes the recordings. */
    @Test
    fun `a card a phone call takes away is no answer`() = assertNull(wake(WakeAsk.What.SEND) { cards.dismissAll() })

    @Test
    fun `with a PIN the press alone is not enough`() {
        pin.set("1234")
        assertEquals(true, wake(WakeAsk.What.USE) {
            screen.dialog!!.looksLike("wake-use")
            screen.tap("変更")
            assertTrue(pad.isOpen)
            "1234".forEach { screen.tap(it.toString()) }
            screen.tap("OK")
        })
        assertNull("left without it", wake(WakeAsk.What.USE) { screen.tap("変更"); screen.tap("キャンセル") })
    }

    @Test
    fun `from the settings recording starts after the card`() {
        consents.askRecordCalls()
        screen.settle()
        screen.dialog!!.looksLike("record-calls")
        assertFalse("record true" in controls.asked)
        screen.tap("オンにする")
        assertTrue("record true" in controls.asked)
    }

    /** Two quick taps: the card is still there for the second. */
    @Test
    fun `only the first press counts`() {
        consents.askRecordCalls()
        screen.settle()
        val button = generateSequence(screen.named("オンにする")) { it.parent as? View }.first { it.isClickable }
        repeat(2) { button.performClick() }
        screen.settle()
        assertEquals(listOf("record true"), controls.asked)
    }

    @Test
    fun `for Muse the press answers its question, which turns it on itself`() {
        val set = mutableListOf<Boolean>()
        answerTo({ RecordAsk.set(on = true, isOn = false) { set += it } }, consents::askRecordCalls) { screen.tap("オンにする") }
        assertEquals(listOf(true), set)
        assertTrue(controls.asked.isEmpty())
    }

    @Test
    fun `a PIN pad that a call takes away is no answer about the recording`() {
        pin.set("1234")
        fun code(act: () -> Unit) = runCatching {
            answerTo({ RecordAsk.set(on = true, isOn = false) {} }, consents::askRecordCalls) { screen.tap("オンにする"); act() }
        }.exceptionOrNull().let { (it as CommandFailure).code }
        assertEquals("no_answer", code { pad.close() })
        assertEquals("declined", code { screen.tap("キャンセル") })
    }

    @Test
    fun `cancelled or taken away, recording stays off`() {
        val set = mutableListOf<Boolean>()
        for (act in listOf({ screen.tap("キャンセル") }, consents::dismissRecordCalls)) {
            assertTrue(runCatching { answerTo({ RecordAsk.set(on = true, isOn = false) { set += it } }, consents::askRecordCalls) { act() } }.isFailure)
        }
        assertTrue(set.isEmpty())
    }
}
