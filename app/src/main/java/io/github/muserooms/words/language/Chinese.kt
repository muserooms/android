package io.github.muserooms.words.language

/** Simplified and traditional: which of them the words come in does not follow the speaker. */
internal object Chinese : SpokenLanguage {
    override val endWords = EndWordList(
        goodbyes = listOf("再见", "再見", "拜拜", "掰掰", "结束对话", "結束對話"),
        endings = listOf("结束", "結束"),
        firstOnly = listOf("取消", "没事", "沒事", "没事了", "沒事了", "算了"),
        leads = listOf("好的", "好", "那", "谢谢", "謝謝", "晚安"),
    )
}
