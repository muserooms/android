package io.github.muserooms.widget

import java.io.File
import java.nio.file.Files
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WidgetMetaTest {
    private val dir: File = Files.createTempDirectory("widget-meta").toFile()

    @Before fun attach() {
        File(dir, "weather.html").writeText("<p>sun</p>")
        File(dir, "weather.json").writeText(
            JSONObject().put("side", "right").put("words", JSONArray(listOf("天気")))
                .put("hosts", WidgetHosts(listOf("api.example.com", "cdn.example.com")).toJson()).toString())
        WidgetControls.attachDirForTest(dir)
    }

    @After fun cleanUp() {
        WidgetControls.attachDirForTest(null)
        dir.deleteRecursively()
    }

    private fun meta() = JSONObject(File(dir, "weather.json").readText())

    @Test fun theOwnersAnswerKeepsTheRestOfTheSettings() {
        WidgetControls.decideHosts("weather", listOf("api.example.com"), allow = true)
        val m = meta()
        assertEquals("right", m.getString("side"))
        assertEquals("天気", m.getJSONArray("words").getString(0))
        val hosts = WidgetHosts.fromJson(m.getJSONObject("hosts"))
        assertEquals(setOf("api.example.com"), hosts.allowed)
        assertEquals(listOf("cdn.example.com"), hosts.pending)
    }

    @Test fun answersFromManyThreadsAreAllKept() {
        val threads = listOf("api.example.com", "cdn.example.com").map { h ->
            Thread { repeat(20) { WidgetControls.decideHosts("weather", listOf(h), allow = true) } }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(setOf("api.example.com", "cdn.example.com"), WidgetHosts.fromJson(meta().getJSONObject("hosts")).allowed)
    }

    @Test fun noTempFileIsLeft() {
        WidgetControls.decideHosts("weather", listOf("cdn.example.com"), allow = false)
        assertTrue(dir.listFiles()!!.none { it.name.startsWith(".") })
    }

    @Test fun theWidgetIsListedWithItsSettings() {
        val w = WidgetControls.widgets.value.single()
        assertEquals("weather", w.name)
        assertTrue(w.right)
    }
}
