package io.github.muserooms.browser

import io.github.muserooms.assertRefused
import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BrowserActionsTest {
    private val actions = BrowserActions(BrowserControls)

    private fun reading(during: () -> Unit) = runCatching {
        BrowserControls.bridge = object : BrowserControls.Bridge {
            override suspend fun eval(script: String): String { during(); return "\"{\\\"text\\\":\\\"secret\\\"}\"" }
            override suspend fun back() = false
            override suspend fun settle(maxMs: Long) = Unit
            override suspend fun desktop() = false
            override suspend fun setDesktop(on: Boolean) = Unit
        }
        try { runBlocking { actions.perform("read", JSONObject()) } } finally { BrowserControls.bridge = null }
    }

    @Test fun switchedOffMuseSeesNothing() {
        BrowserControls.reset()
        assertEquals("secret", reading {}.getOrThrow().getString("text"))
        // Off while the page answers, and off from the start.
        repeat(2) { assertEquals("person_in_control", (reading { BrowserControls.takeOver() }.exceptionOrNull() as? CommandFailure)?.code) }
        BrowserControls.reset()
    }

    @Test fun badArgumentsAreTheCallersMistake() {
        BrowserControls.reset()
        for ((name, params) in listOf("click" to "{}", "click" to """{"id":"x"}""", "type" to """{"id":1}""", "scroll" to "{}", "desktop" to "{}")) {
            try {
                runBlocking { actions.perform(name, JSONObject(params)) }
                fail("accepted $name $params")
            } catch (e: CommandFailure) {
                assertEquals("$name $params", "invalid_params", e.code)
            }
        }
    }

    /** A page that answers each script with the next of [answers], and writes down what is done to it. */
    private class Page(vararg answers: String) : BrowserControls.Bridge {
        private val left = ArrayDeque(answers.toList())
        val steps = mutableListOf<String>()
        var canGoBack = true
        override suspend fun eval(script: String): String { steps += "script"; return JSONObject.quote(left.removeFirst()) }
        override suspend fun back(): Boolean { steps += "back"; return canGoBack }
        override suspend fun settle(maxMs: Long) { steps += "settle" }
        private var computers = false
        override suspend fun desktop() = computers
        override suspend fun setDesktop(on: Boolean) { steps += "desktop $on"; computers = on }
    }

    private fun on(page: BrowserControls.Bridge?, name: String, params: String = "{}"): JSONObject {
        BrowserControls.reset()
        BrowserControls.bridge = page
        try { return runBlocking { actions.perform(name, JSONObject(params)) } }
        finally { BrowserControls.bridge = null; BrowserControls.reset() }
    }

    @Test fun aClickAnswersWithThePageItLedTo() {
        val page = Page("""{"clicked":true}""", """{"title":"Next"}""")
        assertEquals("Next", on(page, "click", """{"id":3}""").getJSONObject("page").getString("title"))
        assertEquals("the new page is read once it is there", listOf("script", "settle", "script"), page.steps)
        // Typing leads to another page only when it is sent.
        val field = Page("""{"typed":true}""")
        assertFalse(on(field, "type", """{"id":3,"text":"a"}""").has("page"))
        assertEquals(listOf("script"), field.steps)
    }

    @Test fun anElementThatIsGoneOrHoldsAPasswordIsRefused() {
        for ((error, code) in listOf("gone" to "invalid_params", "password" to "refused")) {
            val page = Page("""{"error":"$error"}""")
            assertRefused(code) { on(page, "type", """{"id":3,"text":"a","submit":true}""") }
            assertEquals(listOf("script"), page.steps)
        }
    }

    @Test fun goingBackFromTheFirstPageSaysItStayed() {
        val first = Page().apply { canGoBack = false }
        assertFalse(on(first, "back").getBoolean("went_back"))
        assertEquals(listOf("back"), first.steps)
        assertEquals("Before", on(Page("""{"title":"Before"}"""), "back").getJSONObject("page").getString("title"))
    }

    @Test fun pagesForComputersAreAskedForByVoiceOnly() {
        val page = Page("""{"title":"Wide"}""", """{"title":"Wide"}""")
        val answer = on(page, "desktop", """{"on":true}""")
        assertTrue(answer.getBoolean("desktop"))
        assertEquals("Wide", answer.getJSONObject("page").getString("title"))
        assertEquals("the page is read once it has loaded anew", listOf("desktop true", "settle", "script"), page.steps)
        assertTrue("Muse can tell which pages show", on(page, "read").getBoolean("desktop"))
    }

    @Test fun whileMuseIsSwitchedOffThePagesStayAsTheyAre() {
        val page = Page()
        BrowserControls.bridge = page
        BrowserControls.takeOver()
        try {
            assertRefused("person_in_control") { runBlocking { actions.perform("desktop", JSONObject("""{"on":true}""")) } }
            assertEquals(emptyList<String>(), page.steps)
        } finally { BrowserControls.bridge = null; BrowserControls.reset() }
    }

    @Test fun withoutABrowserThereIsNothingToUse() {
        for (name in listOf("read", "back", "scroll", "desktop")) assertRefused("not_open") { on(null, name, """{"direction":"down","on":true}""") }
    }

    /** It closed while it was asked. */
    @Test fun aBrowserThatClosesMeanwhileIsNotOpen() {
        val closing = object : BrowserControls.Bridge by Page() { override suspend fun eval(script: String): String? = null }
        assertRefused("not_open") { on(closing, "read") }
    }
}
