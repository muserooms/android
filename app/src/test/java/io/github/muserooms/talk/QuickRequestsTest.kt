package io.github.muserooms.talk

import io.github.muserooms.FakeContext
import io.github.muserooms.command.testFeatures
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.run
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.MusicOnce
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.talk.quick.QuickCommands
import io.github.muserooms.widget.WidgetControls
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A short request the device cannot read itself: Muse may run it, and then the conversation closes. */
class QuickRequestsTest {
    private var now = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING))
    private val calls = ActiveCall { now }
    private val closed = mutableListOf<Long>()
    /** What was done, in order. */
    private val steps = mutableListOf<String>()
    private var failing = ""
    private val musicOnce = MusicOnce { now }
    private val player = FakePlayer(phone = false)
    private val quick = QuickRequests(scope, state, calls, { closed += it; steps += "close" }, { null }, { name, params, owner ->
        steps += "$name $params $owner"
        if (name == failing) error("no player")
    }, musicOnce, player.state, { now })
    private val call = calls.begin("owner") { true }

    @get:Rule val temp = TemporaryFolder()

    @Before fun noPhrases() { QuickActions.load(FakeContext(temp.root), testFeatures().quickSteps) }

    @After fun clean() {
        scope.cancel()
        QuickActions.setEnabled(true)
        QuickActions.forget()
        WidgetControls.hideShown()
        WidgetControls.attachDirForTest(null)
    }

    private fun ask() = assertFalse(quick.take("ジャズを流して", 0L, call, "owner"))

    @Test fun museRunningItClosesTheCallOnce() {
        ask()
        assertTrue(state.value.quickPending)
        quick.museRan("chat.list")
        quick.museRan("media.play")
        quick.museRan("media.play")
        assertEquals(listOf(call), closed)
    }

    @Test fun afterMoreTalkOrTenSecondsTheCallStays() {
        ask()
        quick.moreSaid(call)
        quick.museRan("media.play")
        ask()
        now = 10_001L
        quick.museRan("media.play")
        assertTrue(closed.isEmpty())
    }

    @Test fun anOldCallsRequestDoesNotCloseTheNextCall() {
        ask()
        calls.finish(call)
        calls.begin("owner") { true }
        quick.museRan("media.play")
        assertTrue(closed.isEmpty())
    }

    @Test fun onlyTheCallThatHoldsTheCardBackLetsItGo() {
        ask()
        quick.showTalk(call + 1)
        assertTrue(state.value.quickPending)
        quick.showTalk(call)
        assertFalse(state.value.quickPending)
    }

    /** Registers おやすみ, as Muse does. */
    private fun goodNight(steps: String) {
        QuickCommands(QuickActions) {}.all().run("quick.add", "phrase" to "おやすみ", "steps" to JSONArray(steps))
    }

    private fun say(words: String) = quick.take(words, 0L, call, "owner").also {
        runBlocking { scope.coroutineContext.job.children.toList().joinAll() }
    }

    @Test fun aRegisteredPhraseClosesTheCallAndThenRunsItsSteps() {
        goodNight("""[{"command":"media.pause"},{"command":"display.set_brightness","params":{"percent":10}}]""")
        assertTrue(say("おやすみ"))
        assertEquals(listOf("close", "media.pause {} owner", """display.set_brightness {"percent":10} owner"""), steps)
        assertEquals(listOf(call), closed)
        assertFalse(state.value.quickPending)
    }

    @Test fun aStepMuseDidAlreadyIsLeftOutAndTheOthersRun() {
        goodNight("""[{"command":"media.next"},{"command":"display.set_brightness","params":{"percent":10}}]""")
        assertTrue(musicOnce.museMayRun("media.next"))
        say("おやすみ")
        assertEquals(listOf("close", """display.set_brightness {"percent":10} owner"""), steps)
    }

    @Test fun aStepThatFailsDoesNotStopTheNext() {
        goodNight("""[{"command":"media.pause"},{"command":"audio.set_volume","params":{"percent":5}}]""")
        failing = "media.pause"
        assertTrue(say("おやすみ"))
        assertEquals("""audio.set_volume {"percent":5} owner""", steps.last())
    }

    @Test fun aWidgetIsShownForAMinuteOrAsLongAsThePhraseSays() {
        val dir = temp.newFolder("widgets")
        File(dir, "weather.html").writeText("<p>weather</p>")
        File(dir, "weather.json").writeText("""{"words":["天気予報"]}""")
        WidgetControls.attachDirForTest(dir)
        fun secondsShown(words: String): Long {
            val before = System.currentTimeMillis()
            assertTrue(words, say(words))
            val until = WidgetControls.shown.value!!.until
            val after = System.currentTimeMillis()
            return listOf(5L, 60L).single { until in before + it * 1000..after + it * 1000 }
        }
        assertEquals(60L, secondsShown("天気予報を表示して"))
        // Too short to be read otherwise.
        goodNight("""[{"command":"widget.show","params":{"name":"weather","seconds":1}}]""")
        assertEquals(5L, secondsShown("おやすみ"))
        assertTrue(say("ウィジェット閉じて"))
        assertNull(WidgetControls.shown.value)
    }

    @Test fun withQuickActionsOffTheConversationJustGoesOn() {
        QuickActions.setEnabled(false)
        assertFalse(say("ジャズを流して"))
        assertFalse(state.value.quickPending)
        quick.museRan("media.play")
        assertTrue(closed.isEmpty())
    }
}
