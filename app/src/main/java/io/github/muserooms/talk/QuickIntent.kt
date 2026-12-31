package io.github.muserooms.talk

import io.github.muserooms.room.WidgetControls
import io.github.muserooms.words.EndWords
import io.github.muserooms.words.SpokenWords

/**
 * Reads a short request as "what" and "do what", in any word order and in Japanese,
 * Chinese or English: 音楽ちょっと止めて, 暂停音乐, stop the music, 天気見せて, show me the weather. Every part of the
 * words must be a known word or a filler (particles, politeness, "the"); anything else (次の予定,
 * 天気を教えて) is not a quick action, so the conversation goes on and Muse answers.
 */
internal object QuickIntent {
    enum class Act(val command: String) {
        NEXT("media.next"), PREVIOUS("media.previous"), PLAY("media.play"), PAUSE("media.pause"),
        RESTART("media.restart"), SHOW("widget.show"), HIDE("widget.hide"), QUEUE("media.show_queue"),
        VOLUME_UP("audio.volume_up"), VOLUME_DOWN("audio.volume_down"),
        BRIGHTER("display.brightness_up"), DARKER("display.brightness_down"),
    }

    /** What the words ask for: an act, for SHOW the widget (null: the newest), and whether only a little (ちょっと). */
    data class Intent(val act: Act, val widget: String? = null, val small: Boolean = false)

    private const val VOLUME = "#volume"
    private const val LIST = "#list"
    private val listWords = listOf("プレイリスト", "再生リスト", "キュー", "曲のリスト", "曲の一覧", "曲一覧", "播放列表", "播放清單", "歌单", "歌單", "playlist", "queue", "upnext")
        .map { EndWords.normalise(it) }
    private const val LIGHT = "#light"
    private const val UP = "#up"
    private const val DOWN = "#down"

    /** Up and down, which need a volume, the music or the screen to mean anything. */
    private val directions: Map<String, String> = buildMap {
        listOf("上げて", "あげて", "上げる", "大きく", "おおきく", "大きめ", "调高", "調高", "调大", "調大", "大声", "大聲", "up", "louder", "raise", "increase", "turnup").forEach { put(it, UP) }
        listOf("下げて", "さげて", "下げる", "小さく", "ちいさく", "小さめ", "调低", "調低", "调小", "調小", "小声", "小聲", "down", "quieter", "lower", "decrease", "turndown").forEach { put(it, DOWN) }
    }.mapKeys { EndWords.normalise(it.key) }
    private val volumeWords = listOf("音量", "ボリューム", "音", "声音", "聲音", "volume", "sound").map { EndWords.normalise(it) }
    private val lightWords = listOf("明るさ", "画面", "輝度", "亮度", "屏幕", "螢幕", "brightness", "screen").map { EndWords.normalise(it) }
    private val smallWords = listOf("ちょっと", "少し", "すこし", "ちょい", "一点", "一點", "bit", "little", "slightly")

    private const val MUSIC = "#music"
    private const val WIDGET = "#widget"
    private const val PLAYER = "#player"

    /** Words that name an act, as they arrive normalised (no ー, lower case). */
    private val acts: Map<String, Act> = buildMap {
        listOf("次の曲", "次の歌", "次", "つぎ", "スキップ", "飛ばして", "とばして", "飛ばす", "曲送り", "下一首", "下一首歌", "下一曲", "切歌", "next", "skip", "ネクスト")
            .forEach { put(it, Act.NEXT) }
        listOf("前の曲", "前の歌", "前", "まえ", "ひとつ前", "一つ前", "1つ前", "戻して", "もどして", "戻る", "曲戻し", "上一首", "上一首歌", "上一曲", "previous", "back", "goback", "プレビアス")
            .forEach { put(it, Act.PREVIOUS) }
        listOf("最初から", "初めから", "はじめから", "頭から", "あたまから", "从头播放", "從頭播放", "从头开始", "從頭開始", "restart", "startover", "fromthestart", "fromthebeginning", "リスタート")
            .forEach { put(it, Act.RESTART) }
        listOf("再生", "かけて", "かける", "流して", "ながして", "流す", "つけて", "再開", "播放", "继续播放", "繼續播放", "继续", "繼續", "放点", "放點", "play", "resume", "start", "プレイ", "レジューム")
            .forEach { put(it, Act.PLAY) }
        listOf("止めて", "とめて", "止める", "停止", "一時停止", "ストップ", "ポーズ", "止まって", "暂停", "暫停", "停止播放", "暂停播放", "暫停播放", "stop", "pause")
            .forEach { put(it, Act.PAUSE) }
        listOf("表示", "見せて", "みせて", "見せる", "出して", "だして", "開いて", "ひらいて", "显示", "顯示", "打开", "打開", "show", "open", "display")
            .forEach { put(it, Act.SHOW) }
        listOf("閉じて", "とじて", "閉じる", "消して", "けして", "隠して", "しまって", "非表示", "关闭", "關閉", "关掉", "關掉", "收起", "close", "hide", "dismiss")
            .forEach { put(it, Act.HIDE) }
        listOf("うるさい", "静かに", "しずかに", "太吵", "太大声", "太大聲", "安静", "安靜", "tooloud", "quiet").forEach { put(it, Act.VOLUME_DOWN) }
        listOf("明るく", "あかるく", "调亮", "調亮", "brighter").forEach { put(it, Act.BRIGHTER) }
        listOf("暗く", "くらく", "调暗", "調暗", "darker", "dim").forEach { put(it, Act.DARKER) }
    }.mapKeys { EndWords.normalise(it.key) }

    /** Words for the music itself. */
    private val musicWords = listOf("音楽", "音乐", "音樂", "歌曲", "曲", "歌", "ミュージック", "music", "song", "track", "ソング", "bgm", "playlist", "プレイリスト")
        .map { EndWords.normalise(it) }

    private val widgetWords = listOf("ウィジェット", "ウイジェット", "ヴィジェット", "ウィジット", "小组件", "小工具", "widget", "widgets")
        .map { EndWords.normalise(it) }

    /** The built-in music player; 音楽のウィジェット means it too. */
    private val playerWords = listOf("音楽プレイヤー", "音楽プレーヤー", "ミュージックプレイヤー", "ミュージックプレーヤー", "プレイヤー", "プレーヤー",
        "音乐播放器", "音樂播放器", "播放器", "music player", "player", "now playing").map { EndWords.normalise(it) }

    /** Words that carry nothing here: particles, politeness, softeners, articles. */
    private val fillers = listOf(
        "お願いします", "お願い", "おねがい", "ください", "ちょうだい", "いただけますか", "してくれる", "してくれ", "して", "します", "しろ",
        "ちょっと", "少し", "いったん", "一旦", "今の", "この", "その", "今", "もう", "早く", "すぐ",
        "もうちょっと", "もう少し", "ちょい", "もっと", "くして", "にして", "すぎ", "過ぎ",
        "请", "請", "一下", "一点", "一點", "帮我", "幫我", "给我", "給我", "把", "的", "了", "吧",
        "please", "the", "a", "an", "my", "this", "it", "me", "to", "now", "go", "on", "again", "can", "you", "could",
        "bit", "little", "slightly", "more", "some", "turn",
        "を", "の", "は", "に", "へ", "で", "も", "が", "って", "て", "よ", "ね",
    ).map { EndWords.normalise(it) }

    /** Signs of a question or a request to talk: never a quick action. */
    private val talkWords = listOf("？", "?", "何", "なに", "なん", "教えて", "について", "どう", "どんな", "誰", "いつ", "なぜ", "どこ",
        "什么", "什麼", "怎么", "怎麼", "吗", "嗎", "告诉", "告訴", "谁", "誰", "为什么", "為什麼", "哪")
    /** English ones, as whole words (show holds how). */
    private val talkEnglish = Regex("\\b(what|whats|which|who|when|why|how|tell|about)\\b")

    /** The longest words a request of this kind runs to, normalised. */
    private const val MAX_LEN = 24

    /** A short request rather than talk: what Muse may run as a quick action when the device cannot read it. */
    fun mayBeRequest(raw: String): Boolean {
        val lower = raw.lowercase()
        if (talkWords.any { lower.contains(it) } || talkEnglish.containsMatchIn(lower.replace("'", ""))) return false
        val t = SpokenWords.asked(raw)
        return t.isNotEmpty() && t.length <= 30
    }

    /**
     * The quick action [raw] asks for, or null. [widgets]: saved widgets, newest last, with what
     * the owner calls them; [topicWords]: topic words (天気) and the name parts they stand for.
     */
    fun parse(raw: String, widgets: List<QuickActions.WidgetRef>, topicWords: Map<String, List<String>>): Intent? {
        val lower = raw.lowercase()
        if (talkWords.any { lower.contains(it) } || talkEnglish.containsMatchIn(lower.replace("'", ""))) return null
        var t = SpokenWords.asked(raw)
        if (t.isEmpty() || t.length > MAX_LEN) return null

        // Every token the words may hold, longest first so 次の曲 wins over 次 and 天気予報 over 天気.
        val tokens = HashMap<String, String>()
        acts.keys.forEach { tokens[it] = "act:$it" }
        musicWords.forEach { tokens[it] = MUSIC }
        listWords.forEach { tokens[it] = LIST }
        directions.forEach { (word, dir) -> tokens[word] = dir }
        volumeWords.forEach { tokens[it] = VOLUME }
        lightWords.forEach { tokens[it] = LIGHT }
        widgetWords.forEach { tokens[it] = WIDGET }
        playerWords.forEach { tokens[it] = PLAYER }
        widgets.forEach { w ->
            w.words.forEach { tokens[EndWords.normalise(it)] = "w:${w.name}" }
            tokens[w.name.replace("-", "").replace("_", "")] = "w:${w.name}"
        }
        topicWords.forEach { (word, keys) ->
            val name = widgets.lastOrNull { w -> keys.any { w.name.contains(it) } }?.name
            tokens.putIfAbsent(word, if (name != null) "w:$name" else "topic")
        }
        val found = ArrayList<String>()
        // Of two as long, the one said first: 一つ前 before 前の曲 in 一つ前の曲.
        val said = t
        for (tok in tokens.keys.sortedWith(compareByDescending<String> { it.length }.thenBy { said.indexOf(it) })) {
            if (tok.isEmpty()) continue
            while (t.contains(tok)) {
                found += tokens.getValue(tok).let { if (it.startsWith("act:")) "act:" + acts.getValue(tok).name else it }
                t = t.replaceFirst(tok, " ")
            }
        }
        // What is left must be fillers only.
        var rest = t.replace(" ", "")
        for (f in fillers.sortedByDescending { it.length }) rest = rest.replace(f, "")
        if (rest.isNotEmpty()) return null

        val small = smallWords.any { lower.contains(it) }
        val dirs = found.filter { it == UP || it == DOWN }.distinct()
        if (dirs.size > 1) return null
        var actsFound = found.filter { it.startsWith("act:") }.map { Act.valueOf(it.removePrefix("act:")) }.distinct()
        // Up or down: the screen when it is named, else the volume (音量, or the music: 音楽を小さく).
        dirs.singleOrNull()?.let { dir ->
            val screen = LIGHT in found
            if (!screen && VOLUME !in found && MUSIC !in found) return null
            if (actsFound.isNotEmpty()) return null
            actsFound = listOf(when {
                screen && dir == UP -> Act.BRIGHTER
                screen -> Act.DARKER
                dir == UP -> Act.VOLUME_UP
                else -> Act.VOLUME_DOWN
            })
        }
        if (actsFound.size != 1) return null
        val act = actsFound.single()
        // The playlist: only shown ("プレイリストを開いて"), with nothing else named.
        if (LIST in found) {
            return if (act == Act.SHOW && found.none { it.startsWith("w:") } && WIDGET !in found && VOLUME !in found && LIGHT !in found)
                Intent(Act.QUEUE) else null
        }
        if (act == Act.VOLUME_UP || act == Act.VOLUME_DOWN || act == Act.BRIGHTER || act == Act.DARKER) {
            return if (found.any { it.startsWith("w:") } || WIDGET in found) null else Intent(act, small = small)
        }
        if (VOLUME in found || LIGHT in found) return null
        val named = found.filter { it.startsWith("w:") }.map { it.removePrefix("w:") }.distinct()
        if ("topic" in found) return null // a topic no saved widget is about
        val music = MUSIC in found
        val widget = WIDGET in found
        val player = PLAYER in found || (music && widget)
        return when (act) {
            Act.SHOW -> when {
                player -> if (named.isEmpty()) Intent(Act.SHOW, WidgetControls.PLAYER) else null
                music -> null
                named.size == 1 -> Intent(Act.SHOW, named.single())
                named.isEmpty() && widget -> Intent(Act.SHOW, null)
                else -> null
            }
            Act.HIDE -> if ((music && !player) || named.size > 1) null else Intent(Act.HIDE)
            // 次 alone or 次の曲 are music; 次 with a widget's name is not.
            else -> if (named.isNotEmpty() || widget) null else Intent(act)
        }
    }
}
