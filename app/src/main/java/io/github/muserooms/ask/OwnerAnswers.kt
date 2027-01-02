package io.github.muserooms.ask

import io.github.muserooms.ask.OwnerAsk.Answer

/**
 * What the owner's words answer to a question: whether Muse may do something, whether to make a phone call, and whether
 * to take Muse's. The words of each language are in [JapaneseAnswers], [EnglishAnswers] and [ChineseAnswers].
 */
internal object OwnerAnswers {
    /**
     * A yes or a no to making a phone call, or null. Only when nothing else is said: the owner's own request
     * ("田中さんに電話かけて") can reach here a moment late, and must not be taken for the yes.
     */
    fun phoneCall(said: String): Boolean? {
        val t = said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」" }.lowercase()
        ChineseAnswers.yesOrNo(t)?.let { return it }
        return if (t in CALL_YES) true else if (t in CALL_NO) false else null
    }

    /** What the owner's words answer, or null if they are about something else. */
    fun permission(said: String): Answer? {
        val t = said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」" }.lowercase()
        if (t.isEmpty() || t.length > 24) return null
        ChineseAnswers.permission(t)?.let { return it }
        // Nothing but the answer: "結構いいね" and "いや、もっと大きくして" are about something else, and "これから出かけるね", or the
        // request itself ("通知読んで") coming late, is no yes.
        if (ONLY_A_NO.matches(t) && (t.startsWith("no") || DENY_WORDS.any { it in t })) return Answer.DENY
        if (!ONLY_AN_ANSWER.matches(t) || ONCE_WORDS.none { it in t }) return null
        return if (ALWAYS_WORDS.any { it in t }) Answer.ALWAYS else Answer.ONCE
    }

    /**
     * The answer to Muse's call: a yes, a no, or null when the words do not say which. Nothing is guessed: "もういいよ",
     * "今日はいいよ" and a bare "大丈夫" can mean either, and other talk is no answer, so the owner is asked again.
     * "いいよ、どうした？" is a yes; "うん、ちょっと待って" and "はい、今忙しい" put it off, which is a no.
     */
    fun museCall(said: String): Boolean? {
        val t = JapaneseAnswers.kana(said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」~〜" }.lowercase())
        val english = said.lowercase().replace('\u2019', '\'')
        if (t.isEmpty() || t.length > 30 || JapaneseAnswers.cannotTell.any { it in t } || EnglishAnswers.cannotTell.containsMatchIn(english)) return null
        if (ChineseAnswers.clearYes(t)) return true
        if (ChineseAnswers.clearNo(t)) return false
        // "問題ない" and "かまわない" hold a "ない", but say yes.
        val rest = JapaneseAnswers.noObjection.fold(t) { text, word -> text.replace(word, "") }
        if (JapaneseAnswers.notNow.any { it in rest } || EnglishAnswers.no.containsMatchIn(english)) return false
        if (DENY_WORDS.any { it in rest }) {
            // "いや、いいよ" says both.
            val without = DENY_WORDS.fold(t) { text, word -> text.replace(word, "") }
            return if (YES_WORDS.any { it in without }) null else false
        }
        if (EITHER_WAY.any { it in t } || JapaneseAnswers.bareFine.matches(t)) return null
        return if (YES.find(t) != null || EnglishAnswers.yes.find(english) != null) true else null
    }

    private val CALL_YES = plain(JapaneseAnswers.callYes + EnglishAnswers.callYes).toSet()
    private val CALL_NO = plain(JapaneseAnswers.callNo + EnglishAnswers.callNo).toSet()
    private val DENY_WORDS = plain(JapaneseAnswers.deny + EnglishAnswers.deny)
    private val ALWAYS_WORDS = plain(JapaneseAnswers.always + EnglishAnswers.always)
    private val ONCE_WORDS = plain(JapaneseAnswers.once + EnglishAnswers.once)
    private val AROUND = plain(JapaneseAnswers.around + EnglishAnswers.around)
    private val ONLY_AN_ANSWER = only(ALWAYS_WORDS + ONCE_WORDS + AROUND)
    private val ONLY_A_NO = only(DENY_WORDS + ALWAYS_WORDS + AROUND + plain(JapaneseAnswers.aroundNo + EnglishAnswers.aroundNo))

    private val YES_WORDS = JapaneseAnswers.yes + JapaneseAnswers.noObjection
    private val YES = Regex(plain(JapaneseAnswers.beforeYes + EnglishAnswers.beforeYes).joinToString("|", "^(?:", ")*(?:") + YES_WORDS.joinToString("|") + ")")
    private val EITHER_WAY = plain(JapaneseAnswers.eitherWay + EnglishAnswers.eitherWay)

    private fun only(words: List<String>) = Regex(words.joinToString("|", "(?:", ")+", transform = Regex::escape))

    /** Without spaces, as the answers are compared. */
    private fun plain(words: List<String>) = words.map { it.replace(" ", "") }
}
