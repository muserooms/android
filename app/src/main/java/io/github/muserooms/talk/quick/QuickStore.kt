package io.github.muserooms.talk.quick

import io.github.muserooms.base.replaceWith
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** The registered phrases in [file]. */
internal class QuickStore(private val file: File) {
    /** What was saved, of steps that are [allowed] now; an action without any is left out. */
    fun read(allowed: (command: String) -> Boolean): List<QuickAction> =
        runCatching { parse(JSONArray(file.readText()), allowed) }.getOrDefault(emptyList())

    /** False when it could not be written; the file is then as before. */
    fun write(actions: List<QuickAction>): Boolean = file.replaceWith(toJson(actions).toString())

    fun delete() { file.delete() }

    private fun parse(json: JSONArray, allowed: (command: String) -> Boolean): List<QuickAction> = (0 until json.length()).mapNotNull { i ->
        val o = json.optJSONObject(i) ?: return@mapNotNull null
        val phrase = o.optString("phrase").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val steps = o.optJSONArray("steps")?.let { arr ->
            (0 until arr.length()).mapNotNull { j ->
                val s = arr.optJSONObject(j) ?: return@mapNotNull null
                val command = s.optString("command").trim()
                if (!allowed(command)) return@mapNotNull null
                QuickAction.Step(command, s.optJSONObject("params") ?: JSONObject())
            }
        }.orEmpty()
        if (steps.isEmpty()) null else QuickAction(phrase, steps)
    }

    companion object {
        /** [actions] as they are saved; Muse reads them so too. */
        fun toJson(actions: List<QuickAction>): JSONArray = JSONArray().apply {
            actions.forEach { a ->
                put(JSONObject().put("phrase", a.phrase).put("steps", JSONArray().apply {
                    a.steps.forEach { put(JSONObject().put("command", it.command).put("params", it.params)) }
                }))
            }
        }
    }
}
