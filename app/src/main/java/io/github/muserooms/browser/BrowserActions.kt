package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONException
import org.json.JSONObject

/** What Muse does on the page shown: it reads it, then clicks, types, scrolls and goes back, as someone at the screen would. */
internal class BrowserActions(private val browser: BrowserControls) {
    private fun notOpen() = CommandFailure("not_open", "The browser is not open; open it with display.open_browser first")

    private suspend fun run(script: String): JSONObject {
        val b = browser.bridge ?: throw notOpen()
        browser.checkAllowed()
        val answer = b.eval(script)
        // Switched off while the page answered: what it said stays here.
        browser.checkAllowed()
        val result = PageScripts.answer(answer ?: throw notOpen())
        when (result.optString("error")) {
            "gone" -> throw CommandFailure("invalid_params", "No such element now; call browser.read again")
            "password" -> throw CommandFailure("refused", "Passwords are typed by the person at the screen, never by you")
        }
        return result
    }

    private suspend fun settled(): JSONObject {
        browser.bridge?.settle(SETTLE_MS)
        return run(PageScripts.read(0, 1200))
    }

    /** Runs browser.[name] (read, click, type, scroll, back, desktop) with [params]; the commands and the debug ADB check share it. */
    suspend fun perform(name: String, params: JSONObject): JSONObject = try {
        performChecked(name, params)
    } catch (e: JSONException) {
        // A missing or mistyped argument (id, text, direction) is the caller's mistake, not a crash.
        throw CommandFailure("invalid_params", e.message ?: "Bad arguments")
    }

    private suspend fun performChecked(name: String, params: JSONObject): JSONObject = when (name) {
        "read" -> {
            val from = params.optInt("from", 0).coerceAtLeast(0)
            val max = params.optInt("max_chars", TEXT_DEFAULT).coerceIn(200, TEXT_MAX)
            run(PageScripts.read(from, max)).put("control", browser.control.value.name.lowercase()).put("desktop", browser.bridge?.desktop() == true)
        }
        "click" -> {
            browser.museActs()
            run(PageScripts.click(params.getInt("id")))
            JSONObject().put("clicked", true).put("page", settled())
        }
        "type" -> {
            browser.museActs()
            val submit = params.optBoolean("submit", false)
            run(PageScripts.type(params.getInt("id"), params.getString("text").take(2000), submit))
            JSONObject().put("typed", true).apply { if (submit) put("page", settled()) }
        }
        "scroll" -> { browser.museActs(); run(PageScripts.scroll(params.getString("direction"))) }
        "back" -> {
            val b = browser.bridge ?: throw notOpen()
            browser.museActs()
            val went = b.back()
            JSONObject().put("went_back", went).apply { if (went) put("page", settled()) }
        }
        "desktop" -> {
            val on = params.getBoolean("on")
            val b = browser.bridge ?: throw notOpen()
            browser.museActs()
            if (!b.setDesktop(on)) throw notOpen()
            JSONObject().put("desktop", on).put("page", settled())
        }
        else -> throw CommandFailure("invalid_params", "unknown browser action $name")
    }

    companion object {
        const val TEXT_DEFAULT = 3000
        const val TEXT_MAX = 8000
        private const val SETTLE_MS = 8_000L
    }
}
