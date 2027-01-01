package io.github.muserooms.widget

import io.github.muserooms.muse.protocol.CommandFailure
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** What widget.save takes, before anything is fetched. */
class WidgetFormTest {
    private fun form(path: String = "workspace/w.zip", vararg more: Pair<String, Any>) =
        WidgetForm.of(JSONObject(mapOf("name" to "weather", "path" to path) + more))

    private fun refused(code: String, path: String = "workspace/w.zip", vararg more: Pair<String, Any>) =
        assertEquals(code, assertThrows(CommandFailure::class.java) { form(path, *more) }.code)

    @Test
    fun `left out, a widget is a card on the left without a window, and its words stay`() {
        val form = form()
        assertTrue(form.zip)
        assertFalse(form.right || form.full)
        assertNull(form.from)
        assertNull(form.words)
    }

    @Test
    fun `the side and the size are read as written, whatever the case`() {
        val form = form(more = arrayOf("side" to " Right", "size" to "FULL"))
        assertTrue(form.right && form.full)
        refused("invalid_params", more = arrayOf("side" to "top"))
        refused("invalid_params", more = arrayOf("size" to "huge"))
    }

    @Test
    fun `a window needs two different times, and may run past midnight`() {
        val form = form(more = arrayOf("from" to "22:00", "to" to "06:30"))
        assertEquals(LocalTime.of(22, 0) to LocalTime.of(6, 30), form.from to form.to)
        for (wrong in listOf(arrayOf("from" to "07:00"), arrayOf("from" to "07:00", "to" to "soon"), arrayOf("from" to "07:00", "to" to "07:00"))) {
            refused("invalid_params", more = arrayOf(*wrong))
        }
    }

    @Test
    fun `each kind has its limit, and only pages reach a host`() {
        assertTrue(form("workspace/w.html").let { it.html && it.maxBytes < form("workspace/w.png").maxBytes })
        refused("unsupported", "workspace/w.exe")
        refused("invalid_params", "workspace/w.png", "hosts" to JSONArray(listOf("api.example.com")))
    }

    @Test
    fun `words are short, few and each only once`() {
        val words = WidgetForm.words(JSONArray(listOf(" 天気 ", "天気", "", "x".repeat(17)) + (1..20).map { "w$it" }))
        assertEquals("天気", words.first())
        assertEquals(WidgetForm.MAX_WORDS, words.size)
        assertEquals("cleared, not left out", emptyList<String>(), form(more = arrayOf("words" to JSONArray())).words)
    }
}
