package io.github.muserooms.ask

/**
 * The owner's answer to a question on the screen (Muse reading the iPhone's notices, a widget
 * reaching a host): no, yes this time, or yes from now on. While a question shows, words said in
 * the conversation answer it too ([answerByVoice]). The words of each language are in [JapaneseAnswers], [EnglishAnswers] and [ChineseAnswers].
 */
object OwnerAsk {
    enum class Answer { ONCE, ALWAYS, DENY }

    /** The question on screen, which takes an answer said aloud; null when none shows. */
    @Volatile var voiceTarget: ((Answer) -> Unit)? = null
        set(value) { field = value; if (value != null) timing.asked() }

    /** The question whether to make a phone call, which takes a yes or a no said aloud; null when none shows. */
    @Volatile var callTarget: ((Boolean) -> Unit)? = null
        set(value) { field = value; if (value != null) timing.asked() }

    /** Words from before a question came up do not answer it. */
    internal val timing = AnswerTiming { System.nanoTime() / 1_000_000 }

    /**
     * A yes or a no to making a phone call, or null. Only when nothing else is said: the owner's own request
     * ("田中さんに電話かけて") can reach here a moment late, and must not be taken for the yes.
     */
    internal fun callAnswer(said: String): Boolean? {
        val t = said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」" }.lowercase()
        ChineseAnswers.yesOrNo(t)?.let { return it }
        return if (t in CALL_YES) true else if (t in CALL_NO) false else null
    }

    /** An answer said in the conversation while a question shows; true if it was one. */
    fun answerByVoice(said: String): Boolean {
        callTarget?.let { target ->
            val yes = callAnswer(said)?.takeIf { timing.counts() } ?: return false
            android.os.Handler(android.os.Looper.getMainLooper()).post { target(yes) }
            return true
        }
        val target = voiceTarget ?: return false
        val answer = voiceAnswer(said)?.takeIf { timing.counts() } ?: return false
        android.os.Handler(android.os.Looper.getMainLooper()).post { target(answer) }
        return true
    }

    /** What the owner's words answer, or null if they are about something else. */
    internal fun voiceAnswer(said: String): Answer? {
        val t = said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」" }.lowercase()
        if (t.isEmpty() || t.length > 24) return null
        ChineseAnswers.permission(t)?.let { return it }
        if (t == "no" || t.startsWith("no,") || DENY_WORDS.any { it in t }) return Answer.DENY
        // Nothing but the answer: "これから出かけるね", or the request itself ("通知読んで") coming late, is no yes.
        if (!ONLY_AN_ANSWER.matches(t) || ONCE_WORDS.none { it in t }) return null
        return if (ALWAYS_WORDS.any { it in t }) Answer.ALWAYS else Answer.ONCE
    }

    /**
     * The answer to Muse's call: a yes, a no, or null when the words do not say which. Nothing is guessed: "もういいよ",
     * "今日はいいよ" and a bare "大丈夫" can mean either, and other talk is no answer, so the owner is asked again.
     * "いいよ、どうした？" is a yes; "うん、ちょっと待って" and "はい、今忙しい" put it off, which is a no.
     */
    internal fun museCallAnswer(said: String): Boolean? {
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
    private val ONLY_AN_ANSWER = Regex((ALWAYS_WORDS + ONCE_WORDS + plain(JapaneseAnswers.around + EnglishAnswers.around))
        .joinToString("|", "(?:", ")+", transform = Regex::escape))

    private val YES_WORDS = JapaneseAnswers.yes + JapaneseAnswers.noObjection
    private val YES = Regex(plain(JapaneseAnswers.beforeYes + EnglishAnswers.beforeYes).joinToString("|", "^(?:", ")*(?:") + YES_WORDS.joinToString("|") + ")")
    private val EITHER_WAY = plain(JapaneseAnswers.eitherWay + EnglishAnswers.eitherWay)

    /** Without spaces, as the answers are compared. */
    private fun plain(words: List<String>) = words.map { it.replace(" ", "") }
}
