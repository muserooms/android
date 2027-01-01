package io.github.muserooms.ui.call

import io.github.muserooms.state.ChatMedia
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.state.picturesLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionTextTest {
    @Test
    fun `Muse's newest reply and what follows it are the latest`() {
        val text = listOf("Good morning", "${USER_LINE}And today?", "Sunny", "${USER_LINE}Thanks").joinToString("\n\n")
        assertEquals(
            listOf(
                CaptionParagraph("Good morning", user = false, latest = false),
                CaptionParagraph("And today?", user = true, latest = false),
                CaptionParagraph("Sunny", user = false, latest = true),
                CaptionParagraph("Thanks", user = true, latest = true),
            ),
            captionParagraphs(text),
        )
    }

    @Test
    fun `before Muse's first reply all of it is the latest`() {
        assertTrue(captionParagraphs("${USER_LINE}One\n\n${USER_LINE}Two").all { it.latest && it.user })
    }

    @Test
    fun `a message's pictures go with its words, not among them`() {
        val media = listOf("a", "b").map { ChatMedia(it, ChatMedia.Kind.IMAGE, "workspace/$it.png") }
        val parts = captionParagraphs("${USER_LINE}Two cats, please\n\nHere they are\n${picturesLine(media)}\n\n${picturesLine(media.take(1))}")
        assertEquals(listOf("Two cats, please", "Here they are", ""), parts.map { it.text })
        assertEquals(listOf(emptyList(), listOf("a", "b"), listOf("a")), parts.map { it.pictures })
    }

    @Test
    fun `the captions ease toward the newest line and always arrive`() {
        assertTrue(captionStep(300, 16) in 1 until 300)
        assertTrue(captionStep(300, 64) > captionStep(300, 16))
        assertEquals(1, captionStep(2, 1))
        assertEquals(-1, captionStep(-2, 1))
        var left = 300
        repeat(200) { if (left > 1) left -= captionStep(left, 16) }
        assertEquals(1, left)
    }
}
