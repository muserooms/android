package io.github.muserooms.talk

import io.github.muserooms.state.ChatMedia
import io.github.muserooms.state.partPictures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A message's words may be spoken as well, and then show once; its pictures are never lost over that. */
class TranscriptPicturesTest {
    private val transcript = CallTranscript()
    private val cat = listOf(ChatMedia("a", ChatMedia.Kind.IMAGE, "workspace/cat.png"))
    private val both = "はい、窓辺の猫です" to listOf("a")
    private fun parts(text: String?) = text!!.split("\n\n").map(::partPictures)

    @Test fun `a message that is not spoken has its words and its pictures`() =
        assertEquals(listOf(both), parts(transcript.addMessage("m", both.first, cat)))

    @Test fun `spoken before it came, only the pictures are new`() {
        transcript.update("r", both.first, final = true)
        assertEquals(listOf(both.first to emptyList(), "" to listOf("a")), parts(transcript.addMessage("m", both.first, cat)))
    }

    @Test fun `spoken after it came, the words move to what is spoken`() {
        transcript.addMessage("m", both.first, cat)
        assertEquals(listOf("" to listOf("a"), both.first to emptyList()), parts(transcript.update("r", both.first, final = true)))
    }

    @Test fun `the same message again changes nothing`() {
        transcript.addMessage("m", both.first, cat)
        assertNull(transcript.addMessage("m", both.first, cat))
    }
}
