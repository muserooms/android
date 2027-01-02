package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.view.View
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.command.noWidgets
import io.github.muserooms.phone.CallOut
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import io.github.muserooms.widget.WidgetHosts
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Muse asks for the contacts: what counts as the owner's yes. */
@RunWith(RobolectricTestRunner::class)
class OwnerQuestionsTest {
    @get:Rule val disk = TemporaryFolder()
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val state = MutableStateFlow(homeState)
    private val pin = OwnerPin.of(screen.activity)
    private val pad = PinPad(screen.activity, screen.root, screen.geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
    private val gate = OwnerGate(screen.activity, pin, pad, { state.value }) {}
    private val widgets = noWidgets()
    private val voice = OwnerAsk()
    private val cards = MuseCards(screen.activity, screen.geo.scale) {}
    private val questions = OwnerQuestions(screen.activity, cards, gate, pad, scope, state, widgets, CallOut(scope), voice, { false }, {})

    @After
    fun done() {
        scope.cancel()
    }

    private fun ask(name: String = "Hanako") = MuseReadGate.Question(MuseReads.CONTACTS, name).also { questions.askMuseReads(it); screen.settle() }
    private fun MuseReadGate.Question.answered() = runBlocking { awaitAnswer(1) }
    private fun say(answer: OwnerAsk.Answer) { voice.voiceTarget?.take(answer); screen.settle() }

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

    /** The owner was about to say yes: a no would tell Muse not to ask again. */
    @Test
    fun `a PIN pad that a call takes away is no answer`() {
        pin.set("1234")
        val question = ask()
        screen.tap("今後も許可")
        pad.close()
        runBlocking { assertNull(question.awaitAnswer(1)) }
        question.answer(OwnerAsk.Answer.ONCE)
        assertNull("it is over, not only waiting", question.answered())
    }

    /** As a phone call does. Muse is told at once, not when the time to answer is over. */
    @Test
    fun `a card that is taken away is no answer`() {
        val question = ask()
        cards.dismissAll()
        screen.settle()
        runBlocking { assertNull(question.awaitAnswer(1)) }
        question.answer(OwnerAsk.Answer.ONCE)
        assertNull("it is over, not only waiting", question.answered())
    }

    /** Or the next "いいよ" in the talk would be taken for an answer to it. */
    @Test
    fun `a card that is gone takes no more words`() {
        for (goes in listOf({ screen.tap("拒否") }, { questions.askMuseReads(null) })) {
            ask()
            assertNotNull(voice.voiceTarget)
            goes()
            screen.settle()
            assertNull(voice.voiceTarget)
        }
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

    @Test
    fun `each thing Muse may read is asked for in its own words, all of them to be read`() {
        val asked = MuseReads.entries.flatMap { what -> listOf(what to "", what to Sensors.LOG) }.map { (what, detail) ->
            questions.askMuseReads(MuseReadGate.Question(what, detail))
            screen.settle()
            assertEquals(what.name, emptyList<String>(), screen.cutOff())
            what to screen.texts().take(2)
        }
        assertEquals("one title each", MuseReads.entries.size, asked.map { it.second.first() }.distinct().size)
        // The last day is more than the moment, and is said.
        for (what in listOf(MuseReads.NEARBY, MuseReads.LIGHT)) assertEquals(what.name, 2, asked.filter { it.first == what }.distinct().size)
        questions.askMuseReads(null)
        assertNull(screen.dialog)
    }

    /** One widget that asks for two hosts, and the answers it got. */
    private fun withWidget(test: (hosts: () -> WidgetHosts) -> Unit) {
        File(disk.root, "weather.html").writeText("<p>Sunny</p>")
        File(disk.root, "weather.json").writeText(JSONObject().put("hosts", WidgetHosts(listOf("a.example", "b.example"), allowed = setOf("a.example")).toJson()).toString())
        widgets.load(disk.root)
        test { widgets.widgets.value.single().hosts }
    }

    @Test
    fun `a widget's new host is asked for with its name, and the answer is the widget's`() = withWidget { hosts ->
        questions.askWidgetHosts()
        screen.settle()
        assertTrue(screen.texts().toString(), "b.example" in screen.texts())
        assertTrue("answered before", "a.example" !in screen.texts())
        screen.tap("今後も許可")
        screen.until { hosts().pending.isEmpty() }
        assertEquals(setOf("a.example", "b.example"), hosts().allowed)
        questions.askWidgetHosts()
        assertNull("nothing is left to ask", screen.dialog)
    }

    /** As many as a widget may ask for at once. */
    @Test
    fun `the buttons stay on the screen however many hosts there are`() {
        for (language in listOf("ja-rJP", "en-rUS", "zh-rCN", "zh-rTW")) for (count in 1..WidgetHosts.MAX_HOSTS) {
            RuntimeEnvironment.setQualifiers("+$language")
            val there = OnScreen()
            File(disk.root, "news.html").writeText("<p>News</p>")
            File(disk.root, "news.json").writeText(JSONObject().put("hosts", WidgetHosts((1..count).map { "api$it.weather.example" }).toJson()).toString())
            widgets.load(disk.root)
            val pad = PinPad(there.activity, there.root, there.geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
            val asking = OwnerQuestions(there.activity, MuseCards(there.activity, there.geo.scale) {}, gate, pad, scope, state, widgets, CallOut(scope), voice, { false }, {})
            run {
                asking.askWidgetHosts()
                there.settle()
                val card = there.dialog!!
                assertEquals("$language $count", emptyList<String>(), there.cutOff())
                card.measure(View.MeasureSpec.makeMeasureSpec(card.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
                assertTrue("$language, $count hosts: ${card.measuredHeight} of ${there.geo.designH}", card.measuredHeight <= there.geo.designH * there.geo.scale)
                if (language == "ja-rJP" && count in listOf(3, WidgetHosts.MAX_HOSTS)) card.looksLike("ask-hosts-$count")
                asking.dismissHosts()
            }
        }
    }

    @Test
    fun `a no and a yes for once are kept apart`() = withWidget { hosts ->
        questions.askWidgetHosts()
        screen.settle()
        screen.tap("拒否")
        screen.until { hosts().pending.isEmpty() }
        assertEquals(setOf("a.example"), hosts().reachable)
    }

    @Test
    fun `it waits while the phone rings, the owner has it rest or it is asked something else`() = withWidget {
        for (busy in listOf(homeState.copy(callFace = CallFace.Ringing(PhoneCaller("Hanako"), canAnswer = true)), homeState.copy(museCalling = true), homeState.copy(resting = true))) {
            state.value = busy
            questions.askWidgetHosts()
            assertNull(screen.dialog)
        }
        state.value = homeState
        val question = ask()
        questions.askWidgetHosts()
        screen.settle()
        assertTrue("Muse's question stays", screen.texts().any { "Hanako" in it })
        screen.tap("拒否")
        assertEquals(OwnerAsk.Answer.DENY, question.answered())
        screen.settle()
        assertTrue("then it is the widget's turn", "b.example" in screen.texts())
        questions.dismissHosts()
        assertNull(screen.dialog)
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
