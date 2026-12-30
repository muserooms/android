package io.github.muserooms.phone

import io.github.muserooms.music.QuickMusic
import io.github.muserooms.talk.EndWords

/** Words that, said to Muse in a phone call, end that call: 電話切って, 切って, 終了, 挂断电话, hang up. */
internal object PhoneWords {
    /** Also as the transcript may write what was heard: 通話切って came as "つわきって". */
    private const val JA_PHONE = "電話|通話|でんわ|つうわ|つわ"
    private const val JA_END = "切って|きって|きっちゃって|きっといて|きる|おわって|おわりにして|おわり|切っちゃって|切っといて|切っておいて|切る|切ろう|切りたい|終わって|終わりにして|終わらせて|終わり|終了|終了して|やめて|止めて"
    private const val JA_CALL = "(えっと|あの|じゃあ|じゃ|もう|この|今の)*($JA_PHONE)(を|は|も)?(もう)?($JA_END)"
    private const val JA_ASK = "(ください|下さい|お願いします|お願い|おねがい|くれますか|くれない|くれる|くれ|もらえますか|もらえる|もらっていい|ほしい|です|ね|よ)*"
    private val japanese = Regex("$JA_CALL$JA_ASK")
    private val japaneseShort = Regex("(もう|この|今の)?(切って|きって|終話|終話して)$JA_ASK")

    private const val EN_CALL = "(the|this|my)?(phonecall|phone|call)"
    private val english = Regex("(please|(can|could|would|will)you(please)?)?(hangup$EN_CALL|(end|disconnect)$EN_CALL)(please|now|forme)*")
    private val englishShort = Regex("(please|(can|could|would|will)you(please)?)?hangup(please|now)*")

    private const val ZH_CUT = "挂断|掛斷|挂了|掛了|挂掉|掛掉"
    private const val ZH_CALL = "电话|電話|通话|通話"
    private val chinese = Regex("(可以|能)?(请|請)?(帮我|幫我)?((把)?($ZH_CALL)($ZH_CUT)|($ZH_CUT)($ZH_CALL)|(挂|掛)(电话|電話)|(结束|結束)(通话|通話))(吧|吗|嗎|好吗|好嗎)?")
    private val chineseShort = Regex("(请|請)?(帮我|幫我)?(挂断|掛斷|挂掉|掛掉)(吧)?")

    /**
     * [first]: nothing was said before in this talk. Someone who calls Muse in a phone call only to say 終了 means the phone call, not
     * the talk just begun. Later on only words that name the call count: 切って or 終了 alone may mean either.
     */
    fun endCall(said: String, first: Boolean = true): Boolean {
        val t = QuickMusic.stripWake(EndWords.normalise(said))
        val kana = hiragana(t)
        return japanese.matches(kana) || english.matches(t) || chinese.matches(t) ||
            first && (EndWords.mayMeanCall(t) || japaneseShort.matches(kana) || englishShort.matches(t) || chineseShort.matches(t))
    }

    private fun hiragana(t: String) = String(CharArray(t.length) { i -> if (t[i] in '\u30A1'..'\u30F6') t[i] - 0x60 else t[i] })
}
