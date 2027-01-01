package io.github.muserooms.ask

import android.os.Looper
import io.github.muserooms.ask.OwnerAsk.Answer
import org.junit.After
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
    private val answers = mutableListOf<Any>()
    private val askedAt = AnswerTiming::class.java.getDeclaredField("askedAt").apply { isAccessible = true }

    @After
    fun noQuestion() { OwnerAsk.voiceTarget = null; OwnerAsk.callTarget = null }

    /** The question has been on the screen for a while. */
    private fun timeToRead() = askedAt.setLong(OwnerAsk.timing, askedAt.getLong(OwnerAsk.timing) - 2_500L)
    private fun mayRead() { OwnerAsk.voiceTarget = { answers += it } }
    private fun mayCall() { OwnerAsk.callTarget = { answers += it } }
    private fun say(words: String) = OwnerAsk.answerByVoice(words).also { shadowOf(Looper.getMainLooper()).idle() }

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

    /** Both show when Muse wants to read something while she asks whether to call: a phone rings at the other end, so that one goes first. */
    @Test
    fun `while a call is asked about nothing else is answered`() {
        mayRead(); mayCall(); timeToRead()
        assertFalse("for the other question", say("今後も許可"))
        assertTrue(say("はい"))
        assertTrue(say("いいえ"))
        assertEquals(listOf<Any>(true, false), answers)
    }

    @Test
    fun `an answer reaches the question it was given to, not the one that came meanwhile`() {
        mayRead(); timeToRead()
        assertTrue(OwnerAsk.answerByVoice("いいよ"))
        OwnerAsk.voiceTarget = { answers += "the next question" }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf<Any>(Answer.ONCE), answers)
    }
}
