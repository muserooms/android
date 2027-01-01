package io.github.muserooms.ui.call

import io.github.muserooms.state.PICTURES_LINE
import org.junit.Assert.assertEquals
import org.junit.Test

class LastTalkTest {
    private val last = LastTalk()

    @Test fun theWordsStayAfterTheConversation() {
        last.follow("owner", "")
        last.follow("owner", "Good morning")
        last.follow("owner", "")
        assertEquals("Good morning", last.words)
    }

    @Test fun thePicturesGoWithTheConversation() {
        last.follow("owner", "")
        last.follow("owner", "Here it is.\n${PICTURES_LINE}a\n\n${PICTURES_LINE}b\n\nAnother one?")
        assertEquals("Here it is.\n\nAnother one?", last.words)
    }

    @Test fun theNextOwnerDoesNotReadThem() {
        last.follow("owner", "")
        last.follow("owner", "Dentist at 10")
        // The words can still be on the screen when the owner is gone already.
        last.follow("", "Dentist at 10")
        assertEquals("", last.words)
        last.follow("", "Dentist at 10")
        last.follow("next owner", "")
        assertEquals("", last.words)
        last.follow("next owner", "Hello")
        assertEquals("Hello", last.words)
    }
}
