package io.github.muserooms.talk

import io.github.muserooms.FakeContext
import io.github.muserooms.assertRefused
import io.github.muserooms.command.testFeatures
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.run
import io.github.muserooms.talk.quick.BuiltInPhrases
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.talk.quick.QuickCommands
import java.io.File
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

/** Phrases Muse registers: only harmless steps, only while the owner has them on, and gone with the owner. */
class QuickActionCommandsTest {
    @get:Rule val temp = TemporaryFolder()
    private var paired = true
    private val app by lazy { FakeContext(temp.root) }
    private val commands = QuickCommands(QuickActions) { if (!paired) throw CommandFailure("unpaired", "This Muse is not paired with the device") }.all()
    private val actions get() = QuickActions.actions.value

    @Before fun start() = QuickActions.load(app, testFeatures().quickSteps)

    @After fun forget() {
        QuickActions.forget()
        app.prefs("quick_actions").kept.clear()
        QuickActions.load(app, testFeatures().quickSteps)
    }

    private fun step(command: String, vararg params: Pair<String, Any?>) =
        JSONObject().put("command", command).put("params", JSONObject(params.toMap()))
    private fun add(phrase: String, vararg steps: JSONObject) = commands.run("quick.add", "phrase" to phrase, "steps" to JSONArray(steps.toList()))
    private fun match(said: String) = QuickActions.match(said, musicActive = false, widgets = emptyList())

    @Test fun aRegisteredPhraseRunsItsStepsAlsoAfterARestart() {
        add("おやすみ", step("media.pause"), step("display.set_brightness", "percent" to 10))
        start()
        val steps = match("ヘイミューズ、おやすみ。")!!
        assertEquals(listOf("media.pause", "display.set_brightness"), steps.map { it.command })
        assertEquals(10, steps[1].params.getInt("percent"))
        assertNull("only the phrase alone", match("おやすみの歌をかけて"))
    }

    @Test fun theSamePhraseReplacesTheOldOne() {
        add("おやすみ", step("media.pause"))
        add("おやすみ。", step("widget.hide"))
        assertEquals("widget.hide", actions.single().steps.single().command)
        commands.run("quick.remove", "phrase" to "おやすみ")
        assertTrue(actions.isEmpty())
        assertRefused("not_found") { commands.run("quick.remove", "phrase" to "おやすみ") }
    }

    @Test fun whatCannotBeSavedIsNotCalledSaved() {
        add("おやすみ", step("media.pause"))
        // Nothing can take the file's place now.
        val file = File(temp.root, QuickActions.FILE)
        file.delete()
        File(file, "in the way").mkdirs()
        assertRefused("failed") { add("おはよう", step("media.play")) }
        assertRefused("failed") { commands.run("quick.remove", "phrase" to "おやすみ") }
        assertEquals("the list stays as it was", listOf("おやすみ"), actions.map { it.phrase })
        file.deleteRecursively()
    }

    @Test fun aStepThatCouldDoHarmRefusesTheWholeAction() {
        val bad = mapOf(
            "invalid_params" to listOf(step("phone.call", "number" to "0"), step("quick.add"), step("audio.set_volume", "percent" to 101), step("display.set_brightness")),
            "not_found" to listOf(step("widget.show", "name" to "missing")),
        )
        for ((code, steps) in bad) for (s in steps) assertRefused(code) { add("おやすみ", step("media.pause"), s) }
        assertRefused("invalid_params") { add("おやすみ") }
        assertRefused("invalid_params") { add("おやすみ", *Array(6) { step("media.pause") }) }
        assertRefused("invalid_params") { add("。", step("media.pause")) }
        assertRefused("invalid_params") { add("あ".repeat(25), step("media.pause")) }
        assertTrue(actions.isEmpty())
    }

    @Test fun anotherOwnersMuseCannotTouchThem() {
        add("おやすみ", step("media.pause"))
        paired = false
        assertRefused("unpaired") { add("おはよう", step("media.play")) }
        assertRefused("unpaired") { commands.run("quick.list") }
        assertRefused("unpaired") { commands.run("quick.remove", "phrase" to "おやすみ") }
        assertEquals(1, actions.size)
    }

    @Test fun whatTheOwnerSwitchedOffStaysOff() {
        add("おやすみ", step("media.pause"))
        assertNotNull(match("音量を下げて"))
        QuickActions.setBuiltIn(BuiltInPhrases.VOLUME_KEY, false)
        start()
        assertNull(match("音量を下げて"))
        assertNotNull(match("画面を暗くして"))
        QuickActions.setEnabled(false)
        start()
        assertNull(match("おやすみ"))
        assertFalse(commands.run("quick.list").getBoolean("enabled"))
    }

    @Test fun aNewOwnerStartsWithNone() {
        add("おやすみ", step("media.pause"))
        QuickActions.forget()
        assertNull(match("おやすみ"))
        start()
        assertTrue(actions.isEmpty())
    }

    @Test fun aDamagedFileIsNoAction() {
        File(temp.root, "quick-actions.json").writeText("[{\"phrase\":")
        start()
        assertTrue(actions.isEmpty())
    }
}
