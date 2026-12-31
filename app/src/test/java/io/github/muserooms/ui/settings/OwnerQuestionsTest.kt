package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Muse asks for the contacts: what counts as the owner's yes. */
@RunWith(RobolectricTestRunner::class)
class OwnerQuestionsTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val state = MutableStateFlow(homeState)
    private val pin = OwnerPin.of(screen.activity)
    private val pad = PinPad(screen.activity, screen.root, screen.geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
    private val gate = OwnerGate(screen.activity, pin, pad, { state.value }) {}
    private val questions = OwnerQuestions(screen.activity, MuseCards(screen.activity, screen.geo.scale) {}, gate, pad, scope, state, { false }, {})

    @After
    fun done() {
        OwnerAsk.voiceTarget = null
        scope.cancel()
    }

    private fun ask(name: String = "Hanako") = MuseReadGate.Question(MuseReads.CONTACTS, name).also { questions.askMuseReads(it); screen.settle() }
    private fun MuseReadGate.Question.answered() = runBlocking { awaitAnswer(1) }
    private fun say(answer: OwnerAsk.Answer) { OwnerAsk.voiceTarget?.invoke(answer); screen.settle() }

    @Test
    fun `each button is its own answer, and the card goes`() {
        for ((button, answer) in listOf("拒否" to OwnerAsk.Answer.DENY, "今回のみ許可" to OwnerAsk.Answer.ONCE, "今後も許可" to OwnerAsk.Answer.ALWAYS)) {
            val question = ask()
            screen.tap(button)
            assertEquals(answer, question.answered())
            assertNull(screen.dialog)
        }
    }

    @Test
    fun `the card tells whom Muse looks for`() {
        ask()
        assertTrue(screen.texts().toString(), screen.texts().any { "Hanako" in it })
        screen.dialog!!.looksLike("ask-contacts")
    }

    @Test
    fun `with a PIN a yes on the screen needs it`() {
        pin.set("1234")
        val question = ask()
        screen.tap("今後も許可")
        assertNull("not yet", question.answered())
        "1234".forEach { screen.tap(it.toString()) }
        screen.tap("OK")
        assertEquals(OwnerAsk.Answer.ALWAYS, question.answered())
    }

    @Test
    fun `leaving the PIN pad is a no`() {
        pin.set("1234")
        val question = ask()
        screen.tap("今回のみ許可")
        screen.tap("キャンセル")
        assertEquals(OwnerAsk.Answer.DENY, question.answered())
    }

    /** Anyone in the room can speak. */
    @Test
    fun `with a PIN a voice can only say no`() {
        pin.set("1234")
        val question = ask()
        say(OwnerAsk.Answer.ALWAYS)
        assertNull(question.answered())
        assertNotNull("the card still asks", screen.dialog)
        say(OwnerAsk.Answer.DENY)
        assertEquals(OwnerAsk.Answer.DENY, question.answered())
    }

    @Test
    fun `without a PIN a voice says yes too`() {
        val question = ask()
        say(OwnerAsk.Answer.ONCE)
        assertEquals(OwnerAsk.Answer.ONCE, question.answered())
    }

    /** The PIN typed for the first question must not allow the second. */
    @Test
    fun `a question that went takes its PIN pad with it`() {
        pin.set("1234")
        ask()
        screen.tap("今回のみ許可")
        assertTrue(pad.isOpen)
        val next = ask("Taro")
        assertTrue("the pad is for a question that is gone", !pad.isOpen)
        assertNull(next.answered())
        assertTrue(screen.texts().any { "Taro" in it })
    }
}
