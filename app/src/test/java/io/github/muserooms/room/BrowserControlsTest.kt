package io.github.muserooms.room

import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserControlsTest {
    @Test fun pageAnswerIsUnquoted() {
        // evaluateJavascript hands back the JSON string as a JSON string literal.
        val o = BrowserControls.parse("\"{\\\"url\\\":\\\"https://muse.ai/\\\",\\\"items\\\":[]}\"")
        assertEquals("https://muse.ai/", o.getString("url"))
    }

    @Test(expected = CommandFailure::class) fun closedBrowser() {
        BrowserControls.parse(null)
    }

    @Test(expected = CommandFailure::class) fun noAnswer() {
        BrowserControls.parse("null")
    }

    @Test fun typedTextCannotBreakOutOfTheScript() {
        val js = BrowserControls.typeScript(3, "a'\"); alert(1); (\"", submit = false)
        assertTrue(js.contains(BrowserControls.jsString("a'\"); alert(1); (\"")))
        assertTrue(js.contains("'password'"))
        assertTrue(js.contains("data-em-id=\"3\""))
        assertTrue(js.contains("if(false)"))
    }

    @Test fun scrollDirections() {
        assertTrue(BrowserControls.scrollScript("down").contains("scrollBy(0,innerHeight*0.8)"))
        assertTrue(BrowserControls.scrollScript("top").contains("scrollTo(0,0)"))
        assertFalse(runCatching { BrowserControls.scrollScript("left") }.isSuccess)
    }

    @Test fun readTakesTheAskedPart() {
        val js = BrowserControls.readScript(100, 500)
        assertTrue(js.contains("text.slice(100,100+500)"))
        assertTrue("never what is in a password field, not as its label either", js.contains("(secret(e)?'':e.value)") && js.contains("if(secret(e)){it.type='password';}else it.value="))
    }

    /** A page's "show" button makes a password field a plain one: only its name and its words tell then. */
    @Test fun aPasswordShownAsTextIsKnownByItsName() {
        val whole = Regex("(^|[^a-z])(pass|pw|pin|otp)([^a-z]|$)", RegexOption.IGNORE_CASE)
        assertTrue("the same words as in the script", "/${whole.pattern}/i" in BrowserControls.SECRET)
        fun secret(name: String) = whole.containsMatchIn(name.replace(Regex("([a-z])([A-Z])"), "$1 $2"))
        for (name in listOf("pass", "userPass", "user_pw", "login-pin", "PIN", "otp", "Enter PIN")) assertTrue(name, secret(name))
        for (name in listOf("passenger", "compass", "shipping", "pincode", "opinion", "bypass", "q")) assertFalse(name, secret(name))
    }

    @Test fun museTakesTheBrowserWhenItActs() {
        BrowserControls.takeOver()
        BrowserControls.reset()
        assertTrue("on when it opens", BrowserControls.allowed.value)
        assertEquals(BrowserControls.Control.PERSON, BrowserControls.control.value)
        BrowserControls.museActs(now = 1_000L)
        assertEquals(BrowserControls.Control.MUSE, BrowserControls.control.value)
        // Idle for a while: the person may use it again.
        BrowserControls.checkIdle(now = 1_000L + BrowserControls.MUSE_IDLE_MS - 1)
        assertEquals(BrowserControls.Control.MUSE, BrowserControls.control.value)
        BrowserControls.checkIdle(now = 1_000L + BrowserControls.MUSE_IDLE_MS)
        assertEquals(BrowserControls.Control.PERSON, BrowserControls.control.value)
    }

    @Test fun takingOverRefusesMuseUntilHandedBack() {
        BrowserControls.reset()
        BrowserControls.museActs(now = 1L)
        BrowserControls.takeOver()
        assertEquals(BrowserControls.Control.PERSON, BrowserControls.control.value)
        val refused = runCatching { BrowserControls.museActs(now = 2L) }.exceptionOrNull() as? CommandFailure
        assertEquals("person_in_control", refused?.code)
        // Another page is refused too, or Muse could get past the switch with it.
        assertTrue(runCatching { BrowserControls.checkAllowed() }.isFailure)
        BrowserControls.handToMuse()
        assertEquals("the page is the person's until Muse acts", BrowserControls.Control.PERSON, BrowserControls.control.value)
        BrowserControls.museActs(now = 4L)
        assertEquals(BrowserControls.Control.MUSE, BrowserControls.control.value)
    }

    private fun reading(during: () -> Unit) = runCatching {
        BrowserControls.bridge = object : BrowserControls.Bridge {
            override suspend fun eval(script: String): String { during(); return "\"{\\\"text\\\":\\\"secret\\\"}\"" }
            override suspend fun back() = false
            override suspend fun settle(maxMs: Long) = Unit
            override suspend fun desktop() = false
            override suspend fun setDesktop(on: Boolean) = Unit
        }
        try { kotlinx.coroutines.runBlocking { BrowserControls.perform("read", org.json.JSONObject()) } } finally { BrowserControls.bridge = null }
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
                kotlinx.coroutines.runBlocking { BrowserControls.perform(name, org.json.JSONObject(params)) }
                org.junit.Assert.fail("accepted $name $params")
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
        override suspend fun eval(script: String): String { steps += "script"; return org.json.JSONObject.quote(left.removeFirst()) }
        override suspend fun back(): Boolean { steps += "back"; return canGoBack }
        override suspend fun settle(maxMs: Long) { steps += "settle" }
        private var computers = false
        override suspend fun desktop() = computers
        override suspend fun setDesktop(on: Boolean) { steps += "desktop $on"; computers = on }
    }

    private fun on(page: Page?, name: String, params: String = "{}"): org.json.JSONObject {
        BrowserControls.reset()
        BrowserControls.bridge = page
        try { return kotlinx.coroutines.runBlocking { BrowserControls.perform(name, org.json.JSONObject(params)) } }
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
            io.github.muserooms.assertRefused(code) { on(page, "type", """{"id":3,"text":"a","submit":true}""") }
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
            io.github.muserooms.assertRefused("person_in_control") { kotlinx.coroutines.runBlocking { BrowserControls.perform("desktop", org.json.JSONObject("""{"on":true}""")) } }
            assertEquals(emptyList<String>(), page.steps)
        } finally { BrowserControls.bridge = null; BrowserControls.reset() }
    }

    @Test fun withoutABrowserThereIsNothingToUse() {
        for (name in listOf("read", "back", "scroll", "desktop")) io.github.muserooms.assertRefused("not_open") { on(null, name, """{"direction":"down","on":true}""") }
    }
}
