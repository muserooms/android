package io.github.muserooms.ask

/** The words of the owner's yes and no in Japanese; [OwnerAnswers] weighs them. Those for Muse's call are in hiragana, as it compares them. */
internal object JapaneseAnswers {
    // Whether to make a phone call: whole answers.
    val callYes = listOf(
        "はい", "うん", "ええ", "お願い", "お願いします", "おねがい", "おねがいします", "発信", "発信して", "かけて", "かけてください", "いいよ", "はいお願いします",
        "うんお願い", "はいかけて", "うんかけて", "オッケー",
    )
    val callNo = listOf("いいえ", "いや", "ううん", "だめ", "ダメ", "やめて", "やめる", "やっぱりやめて", "やっぱりいい", "キャンセル", "かけないで")

    // What Muse may read or do.
    val always = listOf("今後", "いつも", "常に", "ずっと", "次から", "これから")
    val once = listOf("許可", "いいよ", "いいですよ", "オッケー", "はい", "どうぞ", "読んで", "お願い", "うん", "ええ")
    /** For Muse's call, too. */
    val deny = listOf("拒否", "だめ", "ダメ", "駄目", "いいえ", "ううん", "いや", "嫌", "やめ", "しない", "読まないで", "見ないで", "断", "ノー", "のー", "結構")
    /** What may stand around an answer without making it something else. */
    val around = listOf(
        "ヘイミューズ", "あ", "じゃあ", "まあ", "もちろん", "今回", "一度", "のみ", "だけ", "は", "も", "で", "なら", "ね", "よ", "です", "します", "する",
        "して", "ください",
    )
    /** What may stand around a no, besides those. */
    val aroundNo = listOf(
        "許可", "て", "だ", "る", "ります", "お断り", "おく", "おきます", "とく", "いえ", "それ", "これ", "今", "やっぱり", "絶対", "ミューズ", "通知", "連絡先", "録音",
    )

    // Whether to talk with Muse, who calls.
    /** They hold a "ない", but say yes. */
    val noObjection = listOf("問題ない", "問題なし", "構わない", "かまわない")
    val yes = listOf("いいよ", "いいですよ", "いいね", "いいっすよ", "ええよ", "おっけー", "どうぞ", "おねがい", "よろしく", "大丈夫", "うん", "はい", "了解")
    /** What may come before the yes. Not "今日は" or "それは": "今日はいいよ" can say no. */
    val beforeYes = listOf("へいみゅーず", "みゅーず", "もしもし", "もちろん", "全然", "ぜんぜん", "今なら", "いまなら", "今", "いま", "えっと", "えーと", "ああ", "あ", "おお", "お")
    /** Words that put it off: wait, busy, later. */
    val notNow = listOf("待って", "まって", "忙し", "いそがし", "無理", "むり", "あとで", "後で", "今度", "ない")
    /** Words that turn a yes word around, or may: enough, for now, but. */
    val eitherWay = listOf("もう", "今は", "いまは", "別に", "べつに", "って言", "けど", "でも", "ちょっと", "また")
    val cannotTell = listOf("わからない", "分からない", "聞こえない", "きこえない")
    /** "I am fine": come on, or no thanks. "今なら大丈夫" and "大丈夫だよ" do say yes. */
    val bareFine = Regex("(?:ああ|あ|うん|へいみゅーず|みゅーず)*大丈夫(?:です)?")

    /** The same words however the transcript writes them: katakana as hiragana, and the kanji of a yes ("良いよ", "宜しく") as kana. */
    fun kana(text: String): String {
        val b = StringBuilder(text.length)
        for (c in text) b.append(if (c in '\u30A1'..'\u30F6') c - 0x60 else c)
        return b.toString().replace("良い", "いい").replace("善い", "いい").replace("好い", "いい")
            .replace("宜しく", "よろしく").replace("願い", "ねがい")
    }
}
