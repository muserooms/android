package io.github.muserooms.words.language

internal object Japanese : SpokenLanguage {
    override val endWords = EndWordList(
        goodbyes = listOf("バイバイ", "ばいばい", "バイ", "さようなら", "さよなら", "じゃあね", "またね"),
        endings = listOf(
            "終わり", "おわり", "終わって", "終わりで", "終わります", "終わりにして", "終了", "しゅうりょう", "終了して",
            "おしまい", "切って", "通話終了",
        ),
        firstOnly = listOf(
            "もういい", "大丈夫", "だいじょうぶ", "なんでもない", "何でもない", "キャンセル", "ストップ", "止めて", "やめて",
            "間違えた", "間違い",
        ),
        leads = listOf(
            "はい", "うん", "ううん", "じゃあ", "じゃ", "それじゃあ", "それじゃ", "それでは", "では", "もう", "ねえ",
            "ありがとう", "ありがとうございます", "ありがと", "オッケー", "わかった", "分かった", "了解", "おやすみ", "おやすみなさい",
            "ミューズ", "ヘイミューズ",
        ),
        tails = listOf("です", "ください", "します", "して", "ね", "よ", "な"),
    )

    override val quickWords = QuickWordList(
        next = listOf("次の曲", "次の歌", "次", "つぎ", "スキップ", "飛ばして", "とばして", "飛ばす", "曲送り", "ネクスト"),
        previous = listOf("前の曲", "前の歌", "前", "まえ", "ひとつ前", "一つ前", "1つ前", "戻して", "もどして", "戻る", "曲戻し", "プレビアス"),
        restart = listOf("最初から", "初めから", "はじめから", "頭から", "あたまから", "リスタート"),
        play = listOf("再生", "かけて", "かける", "流して", "ながして", "流す", "つけて", "再開", "プレイ", "レジューム"),
        pause = listOf("止めて", "とめて", "止める", "停止", "一時停止", "ストップ", "ポーズ", "止まって"),
        show = listOf("表示", "見せて", "みせて", "見せる", "出して", "だして", "開いて", "ひらいて"),
        hide = listOf("閉じて", "とじて", "閉じる", "消して", "けして", "隠して", "しまって", "非表示"),
        quieter = listOf("うるさい", "静かに", "しずかに"),
        brighter = listOf("明るく", "あかるく"),
        darker = listOf("暗く", "くらく"),
        up = listOf("上げて", "あげて", "上げる", "大きく", "おおきく", "大きめ"),
        down = listOf("下げて", "さげて", "下げる", "小さく", "ちいさく", "小さめ"),
        music = listOf("音楽", "曲", "歌", "ミュージック", "ソング", "プレイリスト"),
        playlist = listOf("プレイリスト", "再生リスト", "キュー", "曲のリスト", "曲の一覧", "曲一覧"),
        volume = listOf("音量", "ボリューム", "音"),
        light = listOf("明るさ", "画面", "輝度"),
        widget = listOf("ウィジェット", "ウイジェット", "ヴィジェット", "ウィジット"),
        player = listOf("音楽プレイヤー", "音楽プレーヤー", "ミュージックプレイヤー", "ミュージックプレーヤー", "プレイヤー", "プレーヤー"),
        little = listOf("ちょっと", "少し", "すこし", "ちょい"),
        fillers = listOf(
            "お願いします", "お願い", "おねがい", "ください", "ちょうだい", "いただけますか", "してくれる", "してくれ", "して", "します", "しろ", "ちょっと", "少し",
            "いったん", "一旦", "今の", "この", "その", "今", "もう", "早く", "すぐ", "もうちょっと", "もう少し", "ちょい", "もっと", "くして", "にして", "すぎ",
            "過ぎ", "を", "の", "は", "に", "へ", "で", "も", "が", "って", "て", "よ", "ね",
        ),
        talk = listOf("？", "何", "なに", "なん", "教えて", "について", "どう", "どんな", "誰", "いつ", "なぜ", "どこ"),
        tails = listOf("お願いします", "お願い", "ください", "ちょうだい", "して", "です", "ね", "よ"),
    )

    override val topics = mapOf(
        "天気" to listOf("weather", "tenki"), "天気予報" to listOf("weather", "tenki"), "週間天気" to listOf("weather"),
        "予報" to listOf("weather", "forecast"), "気温" to listOf("weather", "temp"), "雨" to listOf("rain", "weather"),
        "ニュース" to listOf("news"), "予定" to listOf("calendar", "schedule", "agenda"),
        "カレンダー" to listOf("calendar"), "スケジュール" to listOf("schedule", "calendar"),
        "時計" to listOf("clock"), "株" to listOf("stock"), "株価" to listOf("stock"), "為替" to listOf("fx", "currency", "rate"),
        "電車" to listOf("train", "transit"), "運行" to listOf("train", "transit"), "ゴミ" to listOf("garbage", "trash"),
        "ごみ" to listOf("garbage", "trash"), "献立" to listOf("menu", "recipe"), "レシピ" to listOf("recipe"),
        "メモ" to listOf("memo", "note"), "やること" to listOf("todo", "task"), "タスク" to listOf("task", "todo"),
    )

    override val mainChat = listOf("メイン")
    override fun chatRequests(name: String, chatWord: String) = listOf("$CHAT_START$name(の)?((サイド)?チャット)$chatWord(に|へ)?$CHAT_GO$CHAT_ASK")

    private const val CHAT_START = "(えっと|あの|じゃあ|じゃ|もう|一旦|いったん)*"
    private const val CHAT_GO = "(戻して|もどして|戻って|もどって|戻る|戻ろう|戻りたい|切り替えて|切りかえて|きりかえて|切替えて|切替て|切り替え|切替|変えて|替えて|換えて|かえて|移動して|移って)"
    private const val CHAT_ASK = "(ください|下さい|お願いします|お願い|おねがい|くれますか|くれない|くれる|くれ|もらえますか|もらえる|ほしい|ね|よ)*"
}
