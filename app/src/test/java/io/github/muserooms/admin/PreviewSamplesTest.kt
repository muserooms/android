package io.github.muserooms.admin

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PreviewSamplesTest {
    private fun question(tag: String) = PreviewSamples.of(Locale.forLanguageTag(tag)).question

    @Test fun inTheLanguageOfTheScreen() {
        assertEquals("今日の天気は？", question("ja-JP"))
        for (tag in listOf("zh-CN", "zh-SG", "zh-Hans-CN", "zh")) assertEquals(tag, "今天天气怎么样？", question(tag))
        for (tag in listOf("zh-TW", "zh-HK", "zh-Hant-TW", "zh-Hant")) assertEquals(tag, "今天天氣怎麼樣？", question(tag))
        for (tag in listOf("en-US", "de-DE")) assertEquals(tag, "What's the weather today?", question(tag))
    }
}
