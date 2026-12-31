package io.github.muserooms.words

/**
 * Words that, said on their own, end the call. Goodbyes end it at any point; softer ones
 * ("never mind", "stop") only as the first thing said, where they cannot mean "stop talking".
 */
internal object EndWords {
    /** A goodbye with all that may be around it is no longer than this. */
    private const val LONGEST = 40
    private val goodbyes = setOf(
        "バイバイ", "ばいばい", "バイ", "さようなら", "さよなら", "じゃあね", "またね",
        "再见", "再見", "拜拜", "掰掰", "结束对话", "結束對話", "bye", "byebye", "goodbye", "thatsall",
    )
    /** In a phone call these may mean that call as well as the talk with Muse. */
    private val endings = setOf(
        "終わり", "おわり", "終わって", "終わりで", "終わります", "終わりにして", "終了", "しゅうりょう", "終了して",
        "おしまい", "切って", "通話終了", "结束", "結束", "endcall", "hangup",
    )
    private val firstOnly = setOf(
        "もういい", "大丈夫", "だいじょうぶ", "なんでもない", "何でもない", "キャンセル", "ストップ", "止めて", "やめて",
        "間違えた", "間違い", "取消", "没事", "沒事", "没事了", "沒事了", "算了", "stop", "cancel", "nevermind", "nothing",
    )
    /** What people say before a goodbye. */
    private val leads = listOf(
        "はい", "うん", "ううん", "じゃあ", "じゃ", "それじゃあ", "それじゃ", "それでは", "では", "もう", "ねえ", "ありがとう", "ありがとうございます", "ありがと",
        "オッケー", "わかった", "分かった", "了解", "おやすみ", "おやすみなさい", "ミューズ", "ヘイミューズ",
        "ok", "okay", "alright", "well", "yes", "no", "thanks", "thank you", "good night", "muse", "hey muse",
        "好的", "好", "那", "谢谢", "謝謝", "晚安",
    ).map(::normalise)
    private val tails = listOf("です", "ください", "します", "して", "ね", "よ", "な")

    /**
     * True when [text] is only an end word; [first] when nothing else was said yet in this call. With [phoneHeld], a phone
     * call waits meanwhile: a word that may mean either is not taken for the talk ([mayMeanCall]). A goodbye may have a
     * word or the avatar's [name] around it: はい、バイバイ.
     */
    fun matches(text: String, first: Boolean = true, phoneHeld: Boolean = false, name: String = ""): Boolean =
        isGoodbye(normalise(text), normalise(name)) || isOneOf(text, goodbyes + (if (phoneHeld) emptySet() else endings) + (if (first) firstOnly else emptySet()))

    /** True when [text] is only a word that may end the talk with Muse as well as a phone call held for it: 終了, 終わり. */
    fun mayMeanCall(text: String): Boolean = isOneOf(text, endings)

    private fun isOneOf(text: String, words: Set<String>): Boolean {
        val t = unrepeat(normalise(text))
        if (t.isEmpty()) return false
        if (t in words) return true
        // A polite or soft ending: キャンセルです, バイバイね, 終了します.
        return tails.any { t.length > it.length && t.endsWith(it) && t.removeSuffix(it) in words }
    }

    /** A goodbye, with nothing else but [leads], [name] and more goodbyes before it, and [name] or a soft ending after it. */
    private fun isGoodbye(t: String, name: String): Boolean {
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
