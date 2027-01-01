package io.github.muserooms.words

import io.github.muserooms.words.language.EndWordList
import io.github.muserooms.words.language.SpokenLanguage

/**
 * Words that, said on their own, end the call. Goodbyes end it at any point; softer ones
 * ("never mind", "stop") only as the first thing said, where they cannot mean "stop talking".
 * The words themselves are in `language/`, one file for each language.
 */
internal object EndWords {
    /** A goodbye with all that may be around it is no longer than this. */
    private const val LONGEST = 40
    private val goodbyes = words { it.goodbyes }
    private val goodbyesAsked = goodbyes - words { it.askable }
    private val endings = words { it.endings }
    private val firstOnly = words { it.firstOnly }
    private val leads = words { it.leads }
    private val tails = words { it.tails }

    /** Of all languages, as [normalise] leaves them. */
    private fun words(group: (EndWordList) -> List<String>): Set<String> =
        SpokenLanguage.all.flatMap { group(it.endWords) }.mapTo(LinkedHashSet(), ::normalise)

    /**
     * True when [text] is only an end word; [first] when nothing else was said yet in this call. With [phoneHeld], a phone
     * call waits meanwhile: a word that may mean either is not taken for the talk ([mayMeanCall]). A goodbye may have a
     * word or the avatar's [name] around it: はい、バイバイ. The first words may have the wake word before them, said in one
     * breath: Hey Muse, never mind. Any other word asked as a question (終わり？, That's all?) ends nothing.
     */
    fun matches(text: String, first: Boolean = true, phoneHeld: Boolean = false, name: String = ""): Boolean =
        isGoodbye(normalise(text), normalise(name), if (asks(text)) goodbyesAsked else goodbyes) ||
            !asks(text) && endsNow(first, phoneHeld).let { words -> isOneOf(text, words) || first && isOneOf(SpokenWords.asked(text), words) }

    /** What ends the talk when nothing else is said. */
    private fun endsNow(first: Boolean, phoneHeld: Boolean) = goodbyes + (if (phoneHeld) emptySet() else endings) + (if (first) firstOnly else emptySet())

    /** True when [text] is only a word that may end the talk with Muse as well as a phone call held for it: 終了, 終わり. */
    fun mayMeanCall(text: String): Boolean = isOneOf(text, endings)

    private fun asks(text: String) = text.trimEnd { !it.isLetterOrDigit() && it !in "?？" }.lastOrNull().let { it == '?' || it == '？' }

    private fun isOneOf(text: String, words: Set<String>): Boolean {
        val t = unrepeat(normalise(text))
        if (t.isEmpty()) return false
        if (t in words) return true
        // A polite or soft ending: キャンセルです, バイバイね, 終了します.
        return tails.any { t.length > it.length && t.endsWith(it) && t.removeSuffix(it) in words }
    }

    /** A goodbye, with nothing else but [leads], [name] and more goodbyes before it, and [name] or a soft ending after it. */
    private fun isGoodbye(t: String, name: String, goodbyes: Set<String>): Boolean {
        val around = (leads + name).filter { it.isNotEmpty() }
        /** Whether what is left from [at] on is only that; [said]: a goodbye came already. */
        fun rest(at: Int, said: Boolean): Boolean = when {
            at == t.length -> said
            said && t.substring(at).let { it in tails || it == name } -> true
            else -> goodbyes.any { t.startsWith(it, at) && rest(at + it.length, true) } ||
                !said && around.any { t.startsWith(it, at) && rest(at + it.length, false) }
        }
        return t.length <= LONGEST && rest(0, false)
    }

    /** The same word said twice or more (終わり終わり, バイバイバイバイ) counts as once. */
    private fun unrepeat(t: String): String {
        for (n in 1..t.length / 2) {
            if (t.length % n != 0) continue
            val unit = t.substring(0, n)
            if (unit.repeat(t.length / n) == t && unit.length >= 2) return unit
        }
        return t
    }

    /** Letters and digits only, lower case, with stretched sounds (バイバーイ, 終了ー) folded. */
    internal fun normalise(text: String): String {
        val t = text.lowercase().filter { it.isLetterOrDigit() || it == 'ー' || it == '〜' || it == '~' }
        return t.replace(Regex("[ー〜~]+"), "")
    }
}
