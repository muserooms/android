package io.github.muserooms.phone

import io.github.muserooms.words.EndWords
import io.github.muserooms.words.SpokenWords
import io.github.muserooms.words.language.SpokenLanguage

/** Words that, said to Muse in a phone call, end that call: 電話切って, 切って, 終了, 挂断电话, hang up. */
internal object PhoneWords {
    private val words = SpokenLanguage.all.map { it.phoneCallWords }

    /**
     * [first]: nothing was said before in this talk. Someone who calls Muse in a phone call only to say 終了 means the phone call, not
     * the talk just begun. Later on only words that name the call count: 切って or 終了 alone may mean either.
     */
    fun endCall(said: String, first: Boolean = true): Boolean {
        val asked = SpokenWords.asked(said)
        val t = hiragana(asked)
        return words.any { it.named.matches(t) } || first && (EndWords.mayMeanCall(asked) || words.any { it.short.matches(t) })
    }

    private fun hiragana(t: String) = String(CharArray(t.length) { i -> if (t[i] in '\u30A1'..'\u30F6') t[i] - 0x60 else t[i] })
}
