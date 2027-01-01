package io.github.muserooms.notice.scheduled

import io.github.muserooms.base.CommandArgs
import io.github.muserooms.base.replaceWith
import java.io.File
import java.time.LocalDate
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** The scheduled notices in [file], and the chat the device writes them in. */
internal class NoticeStore(private val file: File) {
    /** [chat] is null until the first message made it. */
    class Saved(val chat: String?, val notices: List<ScheduledNotice>)

    /** What was saved. An entry that does not read is left out, the others stay. */
    fun read(): Saved {
        val root = runCatching { JSONObject(file.readText()) }.getOrNull() ?: JSONObject()
        val chat = root.optString("chat").takeIf { runCatching { UUID.fromString(it).toString() == it }.getOrDefault(false) }
        val arr = root.optJSONArray("notices") ?: JSONArray()
        return Saved(chat, (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::fromJson) })
    }

    /** False when it could not be written; the file is then as before. */
    fun write(saved: Saved): Boolean = file.replaceWith(
        JSONObject().put("chat", saved.chat)
            .put("notices", JSONArray(saved.notices.map { toJson(it).put("last_run", it.lastRun?.toString()) })).toString(),
    )

    private fun fromJson(o: JSONObject): ScheduledNotice? {
        val name = o.optString("name").takeIf { CommandArgs.isName(it) } ?: return null
        val at = CommandArgs.time(o.optString("time")) ?: return null
        val until = CommandArgs.time(o.optString("until")) ?: ScheduledNotice.endAfter(at)
        val days = runCatching { ScheduledNotice.days(o.optString("days")) }.getOrDefault(emptySet())
        val last = o.optString("last_run").takeIf { it.isNotBlank() && it != "null" }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return ScheduledNotice(name, at, until, days, o.optString("side", "left"), o.optString("size", "card"), o.optString("request"), last)
    }

    companion object {
        /** What was set for [n]; Muse reads it too. */
        fun toJson(n: ScheduledNotice): JSONObject = JSONObject().put("name", n.name).put("time", n.at.toString()).put("until", n.until.toString())
            .put("days", ScheduledNotice.words(n.days)).put("side", n.side).put("size", n.size).put("request", n.request)
    }
}
