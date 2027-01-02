package io.github.muserooms.ask

import android.os.Looper
import io.github.muserooms.ask.OwnerAsk.Answer
import io.github.muserooms.muse.protocol.CallSilenceTimer
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.CallCoordinator
import io.github.muserooms.talk.ThreadMessages.Heard
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What is said in a conversation while a question shows: it may open what is the owner's, so it must be meant for it. */
@RunWith(RobolectricTestRunner::class)
class AnswerByVoiceTest {
    private val ask = OwnerAsk()
    private val answers = mutableListOf<Any>()
    /** The owner needs no passcode now. */
    private var trusted = true
    private val askedAt = AnswerTiming::class.java.getDeclaredField("askedAt").apply { isAccessible = true }

    /** The question has been on the screen for a while. */
    private fun timeToRead() = askedAt.setLong(ask.timing, askedAt.getLong(ask.timing) - 2_500L)
    private fun mayRead() { ask.voiceTarget = OwnerAsk.Spoken(Answer.DENY, { trusted }) { answers += it } }
    private fun mayCall() { ask.callTarget = OwnerAsk.Spoken(false, { trusted }) { answers += it } }
    private fun say(words: String) = ask.answerByVoice(words).also { shadowOf(Looper.getMainLooper()).idle() }

    @Test
    fun `without a question a yes is only talk`() {
        assertFalse(say("いいよ"))
        assertTrue(answers.isEmpty())
    }

    @Test
    fun `a yes from before the question could be read opens nothing`() {
        mayRead()
        assertFalse(say("うん"))
        mayCall()
        assertFalse(say("はい"))
        assertTrue(answers.isEmpty())
    }

    @Test
    fun `an answer goes to the question on the screen, other talk does not`() {
        mayRead(); timeToRead()
        assertFalse(say("明日の天気は？"))
        assertTrue(say("今後も許可"))
        assertTrue(say("だめ"))
        assertEquals(listOf<Any>(Answer.ALWAYS, Answer.DENY), answers)
    }

    /** Anyone in the room can speak. */
    @Test
    fun `where a passcode is needed only a no counts`() {
        trusted = false
        mayRead(); timeToRead()
        assertTrue("it was for the question, all the same", say("今後も許可"))
        assertTrue(say("だめ"))
        mayCall(); timeToRead()
        assertTrue(say("はい")); assertTrue(say("いいえ"))
        assertEquals(listOf<Any>(Answer.DENY, false), answers)
    }

    /** Both show when Muse wants to read something while she asks whether to call: a phone rings at the other end, so that one goes first. */
    @Test
    fun `while a call is asked about nothing else is answered`() {
        mayRead(); mayCall(); timeToRead()
        assertFalse("for the other question", say("今後も許可"))
        assertTrue(say("はい"))
        assertTrue(say("いいえ"))
        assertEquals(listOf<Any>(true, false), answers)
    }

    /** "発信" to the card that asks whether to call: said to this device it counts, typed anywhere it does not. */
    @Test
    fun `in a conversation with video only what was said here answers`() {
        var ended = 0
        val talk = CallCoordinator(MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING)), { true }, CallSilenceTimer {}, onEndWord = { ended++ }, onAnswer = ask::answerByVoice) {}
        fun heard(words: String, here: Boolean) { talk.onHeard(Heard(words, here), fromStart = true); shadowOf(Looper.getMainLooper()).idle() }
        mayCall(); timeToRead()
        heard("発信。", here = false)
        assertTrue(answers.isEmpty())
        heard("発信。", here = true)
        heard("キャンセル", here = true)
        assertEquals(listOf<Any>(true, false), answers)
        assertEquals("an answer is no goodbye", 0, ended)
    }

    @Test
    fun `an answer reaches the question it was given to, not the one that came meanwhile`() {
        mayRead(); timeToRead()
        assertTrue(ask.answerByVoice("いいよ"))
        ask.voiceTarget = OwnerAsk.Spoken(Answer.DENY, { true }) { answers += "the next question" }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf<Any>(Answer.ONCE), answers)
    }
}
