package io.github.muserooms.admin

import java.util.Locale

/** The made-up texts of the sample screens ([UiPreview]), in the language of the screen. */
internal class PreviewSamples(
    val question: String,
    val answer: String,
    val remark: String,
    /** What Muse calls about. */
    val topic: String,
    val people: List<String>,
    /** Starts the numbers of [people]; no number like it belongs to anybody. */
    private val number: String,
    /** The one playing is the third. */
    val songs: List<String>,
    val artist: String,
    /** The name of a side chat. */
    val chat: String,
) {
    fun number(n: Int) = "$number$n"

    companion object {
        fun of(locale: Locale): PreviewSamples = when {
            locale.language == "ja" -> japanese
            locale.language != "zh" -> english
            locale.script == "Hant" || locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO") -> traditional
            else -> simplified
        }

        private val songs = listOf("First Snow", "Window Seat", "Morning Light", "Quiet Street", "Paper Boats", "Long Way Home", "Evening Tea", "Last Train")

        private val english = PreviewSamples(
            "What's the weather today?", "Sunny in Tokyo, with a high of 14°C. It gets a little cold in the evening.", "So no umbrella, then",
            "The video is ready", listOf("Hanako Yamada", "Taro Yamada", "Jiro Yamada"), "555-010", songs, "Sample Artist", "Cooking")
        private val japanese = PreviewSamples(
            "今日の天気は？", "東京は晴れで、最高気温は14度です。夕方から少し冷えます。", "じゃあ傘はいらないね",
            "動画ができたよ", listOf("山田 花子", "山田 太郎", "山田 次郎"), "090-0000-000", songs, "Sample Artist", "料理")
        private val simplified = PreviewSamples(
            "今天天气怎么样？", "北京今天晴，最高气温 14 度，傍晚会有点凉。", "那就不用带伞了",
            "视频做好了", listOf("王小明", "王小红", "王小华"), "000-0000-000",
            listOf("初雪", "靠窗的座位", "清晨的光", "安静的街道", "纸船", "回家的路", "傍晚的茶", "末班车"), "示例歌手", "做菜")
        private val traditional = PreviewSamples(
            "今天天氣怎麼樣？", "台北今天晴天，最高氣溫 24 度，傍晚會有點涼。", "那就不用帶傘了",
            "影片做好了", listOf("王小明", "王小美", "王大同"), "000-0000-000",
            listOf("初雪", "靠窗的座位", "清晨的光", "安靜的街道", "紙船", "回家的路", "傍晚的茶", "末班車"), "範例歌手", "料理")
    }
}
