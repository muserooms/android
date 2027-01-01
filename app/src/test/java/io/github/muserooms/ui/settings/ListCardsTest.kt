package io.github.muserooms.ui.settings

import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import io.github.muserooms.R
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.base.QuickStep
import io.github.muserooms.talk.quick.BuiltInPhrases
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.looksLike
import io.github.muserooms.voice.VoiceEnrollment.Hint
import io.github.muserooms.voice.VoiceEnrollment.Line
import io.github.muserooms.voice.VoiceEnrollment.Place
import io.github.muserooms.voice.VoiceEnrollment.Session
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.widget.WidgetControls
import io.github.muserooms.widget.WidgetHosts
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The settings' cards for the widgets' hosts, the quick actions and the voice recordings. */
@RunWith(RobolectricTestRunner::class)
class ListCardsTest {
    @get:Rule val disk = TemporaryFolder()
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val cards = MuseCards(screen.activity, screen.geo.scale) {}

    @Before
    fun saved() {
        val dir = disk.newFolder("widgets")
        for (name in listOf("memo", "weather")) File(dir, name).apply { mkdirs() }.let { File(it, "index.html").writeText(name) }
        File(dir, "weather.json").writeText(JSONObject().put("words", JSONArray(listOf("天気予報")))
            .put("hosts", WidgetHosts(listOf("a.example", "b.example"), allowed = setOf("a.example")).toJson()).toString())
        WidgetControls.attachDirForTest(dir)
        assertEquals("the hosts are read", listOf("a.example", "b.example"), weather().requested)
    }

    @After
    fun done() {
        scope.cancel()
        WidgetControls.attachDirForTest(null)
        QuickActions.forget()
        QuickActions.off.value.forEach { QuickActions.setBuiltIn(it, true) }
    }

    private fun weather() = WidgetControls.widgets.value.single { it.name == "weather" }.hosts
    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } }).orEmpty()
    private fun switch(name: String) = all(screen.dialog!!).filterIsInstance<CompoundButton>().single { it.contentDescription == name }

    @Test
    fun `each host has a switch that shows and changes the owner's answer`() {
        WidgetHostsCard(screen.activity, cards, scope).show(); screen.settle()
        assertTrue("weather" in screen.texts())
        assertFalse("it asked for nothing", "memo" in screen.texts())
        screen.dialog!!.looksLike("widget-hosts")
        assertEquals(listOf(true, false), listOf("a.example", "b.example").map { switch(it).isChecked })
        switch("b.example").performClick()
        screen.until { "b.example" in weather().allowed }
        switch("a.example").performClick()
        screen.until { "a.example" in weather().denied }
    }

    @Test
    fun `without hosts there are no switches`() {
        WidgetControls.attachDirForTest(disk.newFolder("none"))
        WidgetHostsCard(screen.activity, cards, scope).show(); screen.settle()
        assertTrue(all(screen.dialog!!).none { it is CompoundButton })
    }

    @Test
    fun `a widget is listed by what the owner calls it, and its phrase can be switched off`() {
        QuickActionsCard(screen.activity, cards).show(); screen.settle()
        val phrase = screen.texts().single { "天気予報" in it }
        assertTrue(switch(phrase).isChecked)
        switch(phrase).performClick()
        assertEquals(setOf(BuiltInPhrases.widgetKey("weather")), QuickActions.off.value)
    }

    @Test
    fun `a registered phrase is removed from the list and for good`() {
        val files = disk.newFolder("files")
        File(files, QuickActions.FILE).writeText("""[{"phrase":"おやすみ","steps":[{"command":"display.test","params":{}}]}]""")
        val here = object : ContextWrapper(screen.activity) { override fun getFilesDir() = files }
        QuickActions.load(here, listOf(QuickStep("display.test", label = { _, _ -> "部屋を暗くする" })))
        QuickActionsCard(screen.activity, cards).show(); screen.settle()
        assertTrue(screen.texts().containsAll(listOf("おやすみ", "部屋を暗くする")))
        screen.dialog!!.looksLike("quick-actions")
        screen.tap(screen.activity.getString(R.string.action_remove))
        assertTrue(QuickActions.actions.value.isEmpty())
        assertNotNull("the card stays", screen.dialog)
        assertFalse("おやすみ" in screen.texts())
        assertEquals("[]", File(files, QuickActions.FILE).readText())
    }

    private val lines = listOf(Line("owner", "ねえテスト", Place.NEAR), Line("owner", "ねえテスト", Place.ACROSS))
    private fun text(id: Int, vararg with: Any) = screen.activity.getString(id, *with)

    @Test
    fun `the voice card says what to say, from where, and how it went`() {
        val card = VoiceCard(screen.activity, cards, scope, VoiceRecorder({ null }, EarconPlayer { 1f }).enrollment)
        card.follow(Session(lines)); screen.settle()
        fun shows(vararg ids: String) = ids.forEach { assertTrue("$it in ${screen.texts()}", it in screen.texts()) }
        shows(text(R.string.voice_phrase, "ねえテスト"), text(R.string.voice_near), text(R.string.voice_count, 0, 2), text(R.string.voice_say_it))
        screen.dialog!!.looksLike("voice-first")
        for ((hint, id) in listOf(Hint.SHORT to R.string.voice_short, Hint.LONG to R.string.voice_long, Hint.TOO_LOUD to R.string.voice_too_loud)) {
            card.follow(Session(lines, hint = hint)); shows(text(id))
        }
        card.follow(Session(lines, 1, Hint.HEARD))
        shows(text(R.string.voice_across), text(R.string.voice_count, 1, 2), text(R.string.voice_heard))
        card.follow(Session(lines, 2, Hint.HEARD))
        shows(text(R.string.voice_done))
        screen.dialog!!.looksLike("voice-done")
        card.follow(null); screen.settle()
        assertNull(screen.dialog)
    }

    @Test
    fun `with other words next, it says so`() {
        val card = VoiceCard(screen.activity, cards, scope, VoiceRecorder({ null }, EarconPlayer { 1f }).enrollment)
        card.follow(Session(lines + Line("others", "おはよう", Place.NEAR), 2, Hint.HEARD)); screen.settle()
        assertTrue(text(R.string.voice_heard_next) in screen.texts())
        assertTrue(text(R.string.voice_varied) in screen.texts())
        card.follow(null)
    }
}
