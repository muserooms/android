package io.github.muserooms.talk

import io.github.muserooms.state.USER_LINE
import org.junit.Assert.assertEquals
import org.junit.Test

class CallTranscriptTest {
    @Test fun finalTextReplacesDeltasAndCanArriveWithoutThem() {
        val transcript = CallTranscript()
        transcript.update("a", "par", false)
        assertEquals("part", transcript.update("a", "t", false))
        assertEquals("first", transcript.update("a", "first", true))
        assertEquals("first\n\nsecond", transcript.update("b", "second", true))
        assertEquals("first\n\nsecond", transcript.update("b", "second", true))
        assertEquals("x".repeat(2399), transcript.update("c", "x".repeat(2600), true))
    }

    private val transcript = CallTranscript()
    private fun reply(id: String, text: String) = transcript.update(id, text, true)
    private fun user(text: String) = transcript.addUser(text, text)
    private fun lines(vararg l: String) = l.joinToString("\n\n") { if (it.startsWith("me:")) USER_LINE + it.drop(3) else it }

    @Test fun wordsThatArriveAfterTheAnswerBeganSitAboveIt() {
        transcript.userSpoke()
        reply("a", "let me see")
        reply("b", "answer")
        assertEquals(lines("me:question", "let me see", "answer"), user("question"))
    }

    @Test fun aQuickAnswerToAShortReplyStaysBelowIt() {
        transcript.userSpoke()
        user("hello")
        reply("a", "hi")
        assertEquals(lines("me:hello", "hi", "me:thanks"), user("thanks"))
        // The turn is told only after the words: no second place.
        transcript.userSpoke()
        reply("b", "bye")
        assertEquals(lines("me:hello", "hi", "me:thanks", "bye", "me:wait"), user("wait"))
    }

    @Test fun whatMuseSaysFirstStaysFirst() {
        reply("a", "it is time")
        transcript.userSpoke()
        reply("b", "good")
        assertEquals(lines("it is time", "me:ok", "good"), user("ok"))
    }

    @Test fun aNoiseLeavesNoPlaceForLaterWords() {
        reply("a", "one")
        transcript.userSpoke()
        assertEquals(lines("one", "two"), reply("b", "two"))
        transcript.userSpoke()
        reply("c", "three")
        assertEquals(lines("one", "two", "me:stop", "three"), user("stop"))
        assertEquals(lines("one", "two", "me:stop", "three", "me:more"), user("more"))
    }

    @Test fun userLinesStayCountedAfterTrimming() {
        user("question")
        reply("b", "y".repeat(2600))
        assertEquals(true, transcript.hasUserLine)
    }

    /** An empty line parts one speaker from the next: the rest would show as Muse's words. */
    @Test fun aMessageTypedWithEmptyLinesIsAllTheOwners() {
        assertEquals(lines("me:buy milk\nand bread\nthanks"), user("buy milk\n\nand bread\n \n\nthanks"))
    }

    @Test fun aVeryLongMessageOfTheOwnerIsStillTheirs() {
        val shown = user("x".repeat(3_000) + "end")
        assertEquals(USER_LINE, shown.first())
        assertEquals(2400, shown.length)
        assertEquals("end", shown.takeLast(3))
    }

    @Test fun aWrittenMessageStandsInItsPlaceUnlessItIsSpoken() {
        user("hello")
        reply("a", "hi, how are you today")
        assertEquals(null, transcript.addMessage("m1", "Hi, how are you today?"))
        assertEquals(lines("me:hello", "hi, how are you today", "your parcel has arrived"), transcript.addMessage("m2", "your parcel has arrived"))
        assertEquals(null, transcript.addMessage("m2", "your parcel has arrived"))
        // Muse then reads it out: one line is enough.
        assertEquals(lines("me:hello", "hi, how are you today", "Your parcel has arrived."), reply("b", "Your parcel has arrived."))
    }
}
