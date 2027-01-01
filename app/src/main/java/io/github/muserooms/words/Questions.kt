package io.github.muserooms.words

import io.github.muserooms.words.language.SpokenLanguage

/** Whether what Muse said waits for an answer. The endings are in `language/`, one file for each language. Pure. */
internal object Questions {
    private val endings = SpokenLanguage.all.flatMap { it.questionEndings }

    /** True when [text] ends with a question; an emoji, a mark or something in brackets after it, as （笑）, changes nothing. */
    fun endsIn(text: String): Boolean {
        val end = text.replace(REMARK, "").trimEnd { !it.isLetterOrDigit() && it !in MARKS }
        return end.isNotEmpty() && (end.last() in MARKS || end.trimEnd('ー').let { said -> endings.any { said.endsWith(it, ignoreCase = true) } })
    }

    private val REMARK = Regex("""[(（][^()（）]*[)）][^\p{L}\p{N}?？]*$""")
    private const val MARKS = "?？"
}
