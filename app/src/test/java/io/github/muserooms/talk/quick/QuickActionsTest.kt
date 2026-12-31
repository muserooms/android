package io.github.muserooms.talk.quick

import io.github.muserooms.FakeContext
import io.github.muserooms.command.Features
import io.github.muserooms.room.WidgetControls
import io.github.muserooms.words.EndWords
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QuickActionsTest {
    @get:Rule val temp = TemporaryFolder()
    @Before fun offered() = QuickActions.load(FakeContext(temp.root), Features.quickSteps)

    private val widgets = listOf(QuickActions.WidgetRef("morning-news", listOf("ニュース")), QuickActions.WidgetRef("weather-week", listOf("天気予報", "天気", "週間天気")),
        QuickActions.WidgetRef("tv-guide", listOf("番組表", "テレビ欄")))

    private fun widgetStep(said: String) =
        (QuickActions.widgetMatch(EndWords.normalise(said), widgets) as? QuickActions.Match.Steps)?.steps?.single()

    @Test fun showsAWidgetByWhatTheOwnerCallsIt() {
        for (said in listOf("天気予報を表示して", "天気予報表示して", "天気見せて", "週間天気を出してください")) {
            val step = widgetStep(said)
            assertEquals(said, "widget.show", step?.command)
            assertEquals(said, "weather-week", step?.params?.optString("name"))
        }
        assertEquals("morning-news", widgetStep("ニュースを表示して")?.params?.optString("name"))
        assertEquals("tv-guide", widgetStep("ウィジェット表示して")?.params?.optString("name"))
        assertEquals("tv-guide", widgetStep("番組表を見せて")?.params?.optString("name"))
        assertEquals("tv-guide", widgetStep("テレビ欄表示して")?.params?.optString("name"))
        assertEquals("morning-news", widgetStep("morning-news表示して")?.params?.optString("name"))
    }

    /** The app does not guess from a widget's name: Muse knows which one is meant, and shows it. */
    @Test fun aWidgetWithoutWordsIsLeftToMuse() {
        val nameless = listOf(QuickActions.WidgetRef("weather-week"))
        for (said in listOf("天気を表示して", "天気予報を閉じて", "Show the weather", "显示天气")) {
            assertNull(said, QuickActions.match(said, musicActive = true, widgets = nameless))
            assertTrue(said, QuickIntent.mayBeRequest(said))
        }
    }

    @Test fun switchedOffPhrasesAreNot() {
        assertNull(QuickActions.widgetMatch(EndWords.normalise("ウィジェット表示して"), widgets, anyOn = false))
        assertNull(QuickActions.widgetMatch(EndWords.normalise("ウィジェット閉じて"), widgets, hideOn = false))
        assertNull(QuickActions.widgetMatch(EndWords.normalise("天気予報を表示して"), widgets.filter { it.name != "weather-week" }))
    }

    @Test fun showsThePlayerWhileAPhoneIsConnected() {
        val m = QuickActions.match("音楽プレイヤー表示して", musicActive = true, widgets = widgets) as? QuickActions.Match.Steps
        assertEquals(WidgetControls.PLAYER, m?.steps?.single()?.params?.optString("name"))
        assertNull(QuickActions.match("音楽プレイヤー表示して", musicActive = false, widgets = widgets))
    }

    @Test fun closesTheWidget() {
        assertEquals("widget.hide", widgetStep("ウィジェット閉じて")?.command)
        assertEquals("widget.hide", widgetStep("天気予報を閉じて")?.command)
        assertEquals("widget.hide", widgetStep("ウイジェットを閉じて。")?.command)
        val m = QuickActions.match("ミューズ、ウィジェット閉じて", musicActive = false, widgets = widgets) as? QuickActions.Match.Steps
        assertEquals("widget.hide", m?.steps?.single()?.command)
    }

    @Test fun otherWordsAreNot() {
        for (said in listOf("天気予報を教えて", "カレンダーを表示して", "表示して", "明日の天気は？", "ドアを閉じて")) {
            assertNull(said, widgetStep(said))
        }
    }

    @Test fun keepsOnlyAllowedSteps() {
        val parsed = QuickActions.parse(JSONArray("""[
            {"phrase":"おやすみ","steps":[{"command":"media.pause"},{"command":"display.set_brightness","params":{"percent":10}}]},
            {"phrase":"だめ","steps":[{"command":"chat.create"}]}
        ]"""))
        assertEquals(1, parsed.size)
        assertEquals(listOf("media.pause", "display.set_brightness"), parsed[0].steps.map { it.command })
        assertEquals(QuickActions.key("おやすみなさい"), QuickActions.key("おやすみなさい。"))
    }
}
