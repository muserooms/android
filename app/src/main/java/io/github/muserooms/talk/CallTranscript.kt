package io.github.muserooms.talk

import io.github.muserooms.state.ChatMedia
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.state.picturesLine
import io.github.muserooms.words.SameWords

/**
 * The captions: Muse's replies and what the user said, oldest first. User lines start with
 * [USER_LINE] so the screen can set them apart.
 *
 * The user's words arrive as text only later, often after Muse has begun to answer them. So their place is kept
 * when Muse takes them in ([userSpoke]), and the text goes there. Without a kept place they were said last.
 */
internal class CallTranscript {
    /** A user line without text is a place that is kept. */
    private class Line(val user: Boolean, val key: String, var text: String, val pictures: String = "")
    private val lines = ArrayList<Line>()
    private var anonymous = 0L

    /** The reply being spoken now, for the silence timer. */
    var lastReply = ""
        private set
    /** Whether the user has said anything this call; trimming old captions does not undo it. */
    var hasUserLine = false
        private set

    @Synchronized fun update(id: String?, text: String, final: Boolean): String {
        val key = id?.let { "id:$it" } ?: "anonymous:$anonymous"
        val line = lines.lastOrNull { !it.user && it.key == key } ?: Line(false, key, "").also { lines.add(it) }
        line.text = (if (final) text else line.text + text).takeLast(2400)
        lastReply = line.text
        // Muse reads out what it wrote.
        if (final) lines.filter { it.key.startsWith(WRITTEN) && SameWords.covered(it.text, listOf(line.text)) }
            .forEach { if (it.pictures.isEmpty()) lines.remove(it) else it.text = "" }
        if (id == null && final) anonymous++
        return render()
    }

    /** Muse takes in something the user said; its words come later with [addUser], or came just before. */
    @Synchronized fun userSpoke() {
        if (lines.lastOrNull()?.user != true) lines.add(Line(true, "", ""))
    }

    private val Line.isKept get() = user && text.isEmpty()

    @Synchronized fun addUser(id: String?, text: String): String {
        hasUserLine = true
        val said = Line(true, "user:$id", oneParagraph(text))
        val at = lines.indexOfLast { it.isKept }
        if (at >= 0) lines[at] = said else lines.add(said)
        // An older place was for a sound that was no words.
        lines.removeAll { it.isKept }
        return render()
    }

    /** What Muse wrote in the chat, unless it said the same. */
    @Synchronized fun addMessage(id: String, text: String, media: List<ChatMedia> = emptyList()): String? {
        val key = WRITTEN + id
        // Its words may have been spoken; its pictures were not.
        if (media.isNotEmpty() && lines.none { it.key == key }) {
            val spoken = SameWords.covered(text, lines.filter { !it.user }.takeLast(8).map { it.text })
            lines.add(Line(false, key, if (spoken) "" else text, picturesLine(media)))
            return render()
        }
        if (lines.any { it.key == key } || SameWords.covered(text, lines.filter { !it.user }.takeLast(8).map { it.text })) return null
        lines.add(Line(false, key, text))
        return render()
    }

    private fun shown(l: Line) = if (l.user) "$USER_LINE${l.text}" else listOf(l.text, l.pictures).filter { it.isNotEmpty() }.joinToString("\n")

    private fun render(): String {
        while (lines.size > 1 && lines.drop(1).sumOf { shown(it).length + 2 } >= 2400) lines.removeAt(0)
        // One alone can still be too long. Its marks stay: who said it, and its pictures.
        lines.singleOrNull()?.let { it.text = it.text.takeLast(2400 - 1 - it.pictures.length) }
        return lines.filterNot { it.isKept }.joinToString("\n\n") { shown(it) }
    }

    private companion object { const val WRITTEN = "chat:" }
}

private val EMPTY_LINES = Regex("""\n\s*\n+""")

/** [text] without empty lines: those part one speaker from the next. */
internal fun oneParagraph(text: String): String = text.replace(EMPTY_LINES, "\n")
