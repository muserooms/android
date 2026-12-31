package io.github.muserooms.ui.call

import java.lang.Character.UnicodeScript

/** What stands for a person without a photo, as in the phone's contacts. Pure. */
internal object Initials {
    /** The phone's words in place of a name when the caller withholds the number. */
    private val NOBODY = setOf("非通知設定", "非通知", "通知不可能", "公衆電話", "表示圏外", "不明", "No Caller ID", "Unknown", "Unknown Caller", "Private Number")

    /** 山田 花子: 山. Hanako Yamada: HY. Empty for a number or for nobody known. */
    fun of(name: String): String {
        if (name.trim() in NOBODY) return ""
        val words = name.split(' ', '\u3000').filter { it.isNotEmpty() && Character.isLetter(it.codePointAt(0)) }
        val first = words.firstOrNull()?.let(::letter) ?: return ""
        // Two letters only where they are narrow.
        return if (words.size > 1 && narrow(first) && narrow(letter(words.last()))) first + letter(words.last()) else first
    }

    private fun letter(word: String) = String(Character.toChars(word.codePointAt(0))).uppercase()

    private fun narrow(letter: String) = UnicodeScript.of(letter.codePointAt(0)) in setOf(UnicodeScript.LATIN, UnicodeScript.GREEK, UnicodeScript.CYRILLIC)
}
