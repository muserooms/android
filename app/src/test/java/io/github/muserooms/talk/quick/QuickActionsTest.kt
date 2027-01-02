package io.github.muserooms.talk.quick

import io.github.muserooms.FakeContext
import io.github.muserooms.command.FakeHome
import io.github.muserooms.command.Features
import io.github.muserooms.command.testFeatures
import io.github.muserooms.widget.WidgetControls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QuickActionsTest {
    @get:Rule val temp = TemporaryFolder()
    private val quickActions = QuickActions()
    @Before fun offered() = quickActions.load(FakeContext(temp.root), testFeatures().quickSteps)

    /** Without them the owner's saved phrases are dropped when the app starts. */
    @Test fun whatTheFeaturesOfferIsThereAfterAStart() {
        val home = FakeHome()
        val features = Features.of(home)
        features.all.filterIsInstance<QuickActionFeature>().single().load(FakeContext(temp.root))
        assertEquals(emptyList<String>(), features.quickSteps.map { it.command }.filter { home.quickActions.stepOf(it) == null })
        assertEquals("widget.show", home.quickActions.inPhrase("widget.show")?.command)
    }

    /** Muse can ask for several at once; each of them was told to be saved. */
    @Test fun severalAddedAtOnceAreAllKept() {
        val start = java.util.concurrent.CountDownLatch(1)
        val all = (1..40).map { n ->
            kotlin.concurrent.thread { start.await(); quickActions.add(QuickAction("phrase number $n", listOf(QuickAction.Step("widget.show", org.json.JSONObject())))) }
        }
        start.countDown()
        all.forEach { it.join() }
        assertEquals(40, quickActions.actions.value.size)
        val again = QuickActions().also { it.load(FakeContext(temp.root), testFeatures().quickSteps) }
        assertEquals(40, again.actions.value.size)
    }

    private val widgets = listOf(WidgetRef("morning-news", listOf("ニュース")), WidgetRef("weather-week", listOf("天気予報", "天気", "週間天気")),
        WidgetRef("tv-guide", listOf("番組表", "テレビ欄")))

    /** What [said] does with no music, so only the widgets can answer. */
    private fun widgetStep(said: String, off: String? = null) = BuiltInPhrases.find(said, musicActive = false, widgets) { it != off }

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
        val nameless = listOf(WidgetRef("weather-week"))
        for (said in listOf("天気を表示して", "天気予報を閉じて", "Show the weather", "显示天气")) {
            assertNull(said, quickActions.match(said, musicActive = true, widgets = nameless))
            assertTrue(said, QuickIntent.mayBeRequest(said))
        }
    }

    @Test fun switchedOffPhrasesAreNot() {
        assertNull(widgetStep("ウィジェット表示して", off = BuiltInPhrases.WIDGET_ANY))
        assertNull(widgetStep("ウィジェット閉じて", off = BuiltInPhrases.WIDGET_HIDE))
        assertNull(widgetStep("天気予報を表示して", off = BuiltInPhrases.widgetKey("weather-week")))
    }

    @Test fun showsThePlayerWhileAPhoneIsConnected() {
        val m = quickActions.match("音楽プレイヤー表示して", musicActive = true, widgets = widgets)
        assertEquals(WidgetControls.PLAYER, m?.single()?.params?.optString("name"))
        assertNull(quickActions.match("音楽プレイヤー表示して", musicActive = false, widgets = widgets))
    }

    @Test fun closesTheWidget() {
        assertEquals("widget.hide", widgetStep("ウィジェット閉じて")?.command)
        assertEquals("widget.hide", widgetStep("天気予報を閉じて")?.command)
        assertEquals("widget.hide", widgetStep("ウイジェットを閉じて。")?.command)
        val m = quickActions.match("ミューズ、ウィジェット閉じて", musicActive = false, widgets = widgets)
        assertEquals("widget.hide", m?.single()?.command)
    }

    @Test fun otherWordsAreNot() {
        for (said in listOf("天気予報を教えて", "カレンダーを表示して", "表示して", "明日の天気は？", "ドアを閉じて")) {
            assertNull(said, widgetStep(said))
        }
    }

    @Test fun keepsOnlyAllowedSteps() {
        val file = temp.newFile().apply { writeText("""[
            {"phrase":"おやすみ","steps":[{"command":"media.pause"},{"command":"display.set_brightness","params":{"percent":10}}]},
            {"phrase":"だめ","steps":[{"command":"chat.create"}]}
        ]""") }
        val parsed = QuickStore(file).read { quickActions.inPhrase(it) != null }
        assertEquals(1, parsed.size)
        assertEquals(listOf("media.pause", "display.set_brightness"), parsed[0].steps.map { it.command })
        assertEquals(QuickAction.key("おやすみなさい"), QuickAction.key("おやすみなさい。"))
    }
}
