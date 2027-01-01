package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageScriptsTest {
    @Test fun pageAnswerIsUnquoted() {
        // evaluateJavascript hands back the JSON string as a JSON string literal.
        val o = PageScripts.answer("\"{\\\"url\\\":\\\"https://muse.ai/\\\",\\\"items\\\":[]}\"")
        assertEquals("https://muse.ai/", o.getString("url"))
    }

    @Test(expected = CommandFailure::class) fun noAnswer() {
        PageScripts.answer("null")
    }

    @Test fun typedTextCannotBreakOutOfTheScript() {
        val js = PageScripts.type(3, "a'\"); alert(1); (\"", submit = false)
        assertTrue(js.contains(PageScripts.jsString("a'\"); alert(1); (\"")))
        assertTrue(js.contains("'password'"))
        assertTrue(js.contains("data-em-id=\"3\""))
        assertTrue(js.contains("if(false)"))
    }

    @Test fun scrollDirections() {
        assertTrue(PageScripts.scroll("down").contains("scrollBy(0,innerHeight*0.8)"))
        assertTrue(PageScripts.scroll("top").contains("scrollTo(0,0)"))
        assertFalse(runCatching { PageScripts.scroll("left") }.isSuccess)
    }

    @Test fun readTakesTheAskedPart() {
        val js = PageScripts.read(100, 500)
        assertTrue(js.contains("text.slice(100,100+500)"))
        assertTrue("never what is in a password field, not as its label either", js.contains("(secret(e)?'':e.value)") && js.contains("if(secret(e)){it.type='password';}else it.value="))
    }

    /** A page's "show" button makes a password field a plain one: only its name and its words tell then. */
    @Test fun aPasswordShownAsTextIsKnownByItsName() {
        val whole = Regex("(^|[^a-z])(pass|pw|pin|otp)([^a-z]|$)", RegexOption.IGNORE_CASE)
        assertTrue("the same words as in the script", "/${whole.pattern}/i" in PageScripts.SECRET)
        fun secret(name: String) = whole.containsMatchIn(name.replace(Regex("([a-z])([A-Z])"), "$1 $2"))
        for (name in listOf("pass", "userPass", "user_pw", "login-pin", "PIN", "otp", "Enter PIN")) assertTrue(name, secret(name))
        for (name in listOf("passenger", "compass", "shipping", "pincode", "opinion", "bypass", "q")) assertFalse(name, secret(name))
    }
}
