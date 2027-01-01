package io.github.muserooms.notice

import android.content.Context
import io.github.muserooms.base.CommandArgs
import io.github.muserooms.base.replaceWith
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.room.widgetSize
import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Scheduled notices: Muse asks the device to remind it at a time of day, and at that time the
 * device sends Muse the request in a chat of its own. Muse then
 * makes the widget, for example a morning news summary, and saves it with widget.save.
 */
object NoticeControls {
    const val FILE = "notices.json"
    /** The device asks this long before the time to show, so the widget is ready by then. */
    const val LEAD_MINUTES = 10L
    /** A request more than this late (the device was off) is skipped until the next day. */
    private const val LATE_LIMIT_MINUTES = 60L
    private const val MAX_NOTICES = 8
    private const val MAX_REQUEST = 600

    data class Notice(
        val name: String,
        val at: LocalTime,
        val until: LocalTime,
        val days: Set<DayOfWeek>,
        val side: String,
        val size: String,
        val request: String,
        val lastRun: LocalDate?,
    )

    private var file: File? = null
    /** The screen reads it too, without waiting for a save. */
    @Volatile private var notices: List<Notice> = emptyList()
    /** Being sent now, by name, with the day of the last one that surely went: a restart meanwhile sends it again. */
    private var sending = emptyMap<String, LocalDate?>()
    /** The chat the device writes in; created by the first message and kept. */
    private var chatId: String? = null

    @Synchronized
    fun load(ctx: Context) {
        val f = File(ctx.filesDir, FILE)
        file = f
        sending = emptyMap()
        val root = runCatching { JSONObject(f.readText()) }.getOrNull() ?: JSONObject()
        chatId = root.optString("chat").takeIf { runCatching { UUID.fromString(it).toString() == it }.getOrDefault(false) }
        val arr = root.optJSONArray("notices") ?: JSONArray()
        notices = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::fromJson) }
    }

    @Synchronized
    fun all(): List<Notice> = notices

    /** The chat id for device requests, made on first use. */
    @Synchronized
    fun chat(): String = chatId ?: UUID.randomUUID().toString().also { chatId = it; save() }

    /** Forgets the chat, for example when the first message could not create it. */
    @Synchronized
    fun resetChat() { chatId = null; save() }

    /**
     * Notices to send now: the ask time (the show time less [LEAD_MINUTES]) has passed today,
     * not by more than an hour, on one of its days, and it has not been sent today. A later call
     * does not repeat it. Say what became of each: [settled] or [notSent].
     */
    @Synchronized
    fun takeDue(now: LocalDateTime): List<Notice> {
        val due = notices.mapNotNull { n -> dueDay(n, now)?.let { n to it } }
        if (due.isEmpty()) return emptyList()
        sending = sending + due.associate { (n, _) -> n.name to n.lastRun }
        notices = notices.map { n -> due.find { it.first.name == n.name }?.let { n.copy(lastRun = it.second) } ?: n }
        return due.map { it.first }
    }

    /** [n], as [takeDue] gave it, went out, or is given up for this time: it is not sent again, also after a restart. */
    @Synchronized
    fun settled(n: Notice) {
        if (n.name !in sending) return
        sending = sending - n.name
        save()
    }

    /** [n], as [takeDue] gave it, never went out: it is due again while its time has not passed. */
    @Synchronized
    fun notSent(n: Notice) {
        notices = notices.map { if (it.name == n.name && it.at == n.at) it.copy(lastRun = n.lastRun) else it }
        sending = sending - n.name
        save()
    }

    /** Whether a send that ended in [e] surely never reached Muse: refused, or no link to send it on. Otherwise it may have, and is not sent twice. */
    internal fun neverArrived(e: Exception): Boolean = e.message.orEmpty().let {
        it == NO_LINK || it == LINK_LOST || refused(e)
    }

    /** Whether the chat it was sent to may be the reason: the server no longer knows it, or never made it. */
    internal fun chatInDoubt(e: Exception): Boolean = !neverArrived(e) || refused(e)

    /** Muse's side refused it, for example because it no longer knows the chat. */
    internal fun refused(e: Exception): Boolean = e.message.orEmpty().let { it == "Chat request rejected" || REFUSED.matches(it) }

    /** What the SDK says before a message has left. */
    private const val NO_LINK = "WebSocket not connected"
    private const val LINK_LOST = "WebSocket send failed"
    private val REFUSED = Regex("Chat request refused: HTTP 4\\d\\d")
    private const val MOST_TRIES = 3
    private var tries = emptyMap<String, Int>()

    /** Makes [n] due again after a send that never arrived, up to [MOST_TRIES] sends for one showing. */
    @Synchronized
    fun sendAgain(n: Notice): Boolean {
        val key = "${n.name} ${n.lastRun}"
        val sent = (tries[key] ?: 0) + 1
        // Only the ones that fail now matter: a new showing has another key.
        tries = tries.filterKeys { !it.startsWith("${n.name} ") } + (key to sent)
        if (sent >= MOST_TRIES) return false
        notSent(n)
        return true
    }

    /**
     * The day whose showing is to be asked for now, if any. Near midnight it is not always today's: a 00:05 notice asks at 23:55,
     * and one of 23:55 may still be late at 00:20.
     */
    private fun dueDay(n: Notice, now: LocalDateTime): LocalDate? = (-1L..1L).map(now.toLocalDate()::plusDays).firstOrNull { day ->
        val ask = LocalDateTime.of(day, n.at).minusMinutes(LEAD_MINUTES)
        (n.days.isEmpty() || day.dayOfWeek in n.days) && n.lastRun != day &&
            !now.isBefore(ask) && !now.isAfter(ask.plusMinutes(LATE_LIMIT_MINUTES))
    }

    internal fun isDue(n: Notice, now: LocalDateTime): Boolean = dueDay(n, now) != null

    /** Whether the notice [name] is for other days than the one on which its showing, daily from [from], began. */
    fun restsNow(name: String, from: LocalTime, now: LocalDateTime): Boolean {
        val days = notices.find { it.name == name }?.days.orEmpty()
        val began = if (now.toLocalTime() >= from) now.toLocalDate() else now.toLocalDate().minusDays(1)
        return days.isNotEmpty() && began.dayOfWeek !in days
    }

    /** The message the device sends Muse when a notice is due. */
    fun message(n: Notice): String =
        "[Echo Show scheduled notice \"${n.name}\"] ${n.request}\n" +
            "Make it now and save it with widget.save: name \"${n.name}\", side ${n.side}, size ${n.size}, " +
            "from ${n.at}, to ${n.until}. If it is already a zip widget that reads data.json, just send new data with widget.save_data. " +
            "Keep it short and readable from 2 m. " +
            "This is an automatic request from the Echo Show; no reply in this chat is needed."

    fun commands(geo: ScreenGeometry = ScreenGeometry.current, guard: () -> Unit): List<Command> = listOf(
        Command(
            name = "notice.schedule",
            description = "Have the Echo Show ask you every day (or on some days) to make a widget, e.g. a morning news summary. " +
                "${LEAD_MINUTES} minutes before the time it sends the request in its own chat, waking your VM; " +
                "make the widget and save it with widget.save. Same name replaces it.",
            required = mapOf(
                "name" to Parameter(JsonType.STRING, "Notice name, also the widget's name: lowercase letters, digits, - or _, up to 32 characters."),
                "time" to Parameter(JsonType.STRING, "When the widget should be on screen, HH:MM device local time."),
                "request" to Parameter(JsonType.STRING, "What to make then, in your own words, up to $MAX_REQUEST characters (e.g. today's top news in five lines)."),
            ),
            optional = mapOf(
                "until" to Parameter(JsonType.STRING, "When to stop showing it, HH:MM; default three hours after time."),
                "days" to Parameter(JsonType.STRING, "Days, e.g. mon,tue,wed,thu,fri; default every day."),
                "side" to Parameter(JsonType.STRING, "left (default) or right."),
                "size" to Parameter(JsonType.STRING, "card (default, ${geo.widgetSize(false)}) or full (${geo.widgetSize(true)})."),
            ),
        ) { params ->
            guard()
            val name = checkName(params.optString("name", ""))
            val at = parseTime(params.optString("time", "")) ?: throw CommandFailure("invalid_params", "time is HH:MM")
            val until = params.optString("until", "").takeIf { it.isNotBlank() }?.let {
                parseTime(it) ?: throw CommandFailure("invalid_params", "until is HH:MM")
            } ?: at.plusHours(3)
            if (until == at) throw CommandFailure("invalid_params", "until must differ from time")
            val request = params.optString("request", "").trim()
            if (request.isEmpty() || request.length > MAX_REQUEST) throw CommandFailure("invalid_params", "request is 1 to $MAX_REQUEST characters")
            val days = parseDays(params.optString("days", ""))
            val side = params.optString("side", "left").trim().lowercase().ifEmpty { "left" }
            if (side != "left" && side != "right") throw CommandFailure("invalid_params", "side is left or right")
            val size = params.optString("size", "card").trim().lowercase().ifEmpty { "card" }
            if (size != "card" && size != "full") throw CommandFailure("invalid_params", "size is card or full")
            val notice = Notice(name, at, until, days, side, size, request, null)
            synchronized(this) {
                if (notices.none { it.name == name } && notices.size >= MAX_NOTICES) {
                    throw CommandFailure("full", "Up to $MAX_NOTICES notices; remove one first")
                }
                // Set up after today's ask time: start tomorrow rather than at once.
                val now = LocalDateTime.now()
                val fresh = dueDay(notice, now)?.let { notice.copy(lastRun = it) } ?: notice
                sending = sending - name
                keep(notices.filter { it.name != name } + fresh)
            }
            JSONObject().put("saved", name).put("asks_at", at.minusMinutes(LEAD_MINUTES).toString())
                .put("shows", "$at-$until").put("days", if (days.isEmpty()) "every day" else days.joinToString(",") { it.name.take(3).lowercase() })
                .put("note", "If something is due today and you can make it now, also save the widget now.")
        },
        Command(name = "notice.list", description = "List your scheduled notices on the Echo Show.") { _ ->
            guard()
            JSONObject().put("notices", JSONArray(all().map { toJson(it).apply { remove("last_run") } }))
        },
        Command(
            name = "notice.remove",
            description = "Stop a scheduled notice. Its widget stays until you remove it with widget.remove.",
            required = mapOf("name" to Parameter(JsonType.STRING, "Notice name.")),
        ) { params ->
            guard()
            val name = checkName(params.optString("name", ""))
            synchronized(this) {
                if (notices.none { it.name == name }) throw CommandFailure("not_found", "No notice named $name")
                keep(notices.filter { it.name != name })
            }
            JSONObject().put("removed", name)
        },
    )

    /** Sends a notice now from an adb broadcast, for checking without waiting for its time. */
    @Synchronized
    fun forTest(name: String): Notice? = notices.firstOrNull { it.name == name }

    /** Muse changed the list to [list]. Muse is told when it could not be saved, and the old one stays. */
    private fun keep(list: List<Notice>) {
        val before = notices
        notices = list
        if (save()) return
        notices = before
        throw CommandFailure("failed", "Could not save the notices")
    }

    private fun save(): Boolean {
        val f = file ?: return true
        val root = JSONObject().put("chat", chatId).put("notices", JSONArray(notices.map { toJson(if (it.name in sending) it.copy(lastRun = sending[it.name]) else it) }))
        return f.replaceWith(root.toString())
    }

    private fun toJson(n: Notice) = JSONObject().put("name", n.name).put("time", n.at.toString()).put("until", n.until.toString())
        .put("days", n.days.joinToString(",") { it.name.take(3).lowercase() }).put("side", n.side).put("size", n.size)
        .put("request", n.request).put("last_run", n.lastRun?.toString())

    private fun fromJson(o: JSONObject): Notice? {
        val name = o.optString("name").takeIf { CommandArgs.isName(it) } ?: return null
        val at = parseTime(o.optString("time")) ?: return null
        val until = parseTime(o.optString("until")) ?: at.plusHours(3)
        val days = runCatching { parseDays(o.optString("days")) }.getOrDefault(emptySet())
        val last = o.optString("last_run").takeIf { it.isNotBlank() && it != "null" }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return Notice(name, at, until, days, o.optString("side", "left"), o.optString("size", "card"), o.optString("request"), last)
    }

    private fun checkName(raw: String): String = CommandArgs.name(raw)

    private fun parseTime(raw: String): LocalTime? = CommandArgs.time(raw)

    internal fun parseDays(raw: String): Set<DayOfWeek> {
        val parts = raw.split(',', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return parts.map { p ->
            DayOfWeek.values().firstOrNull { it.name.lowercase().startsWith(p.take(3)) && p.length >= 3 }
                ?: throw CommandFailure("invalid_params", "days are like mon,tue,wed")
        }.toSet()
    }

    const val GUIDE = """
## Scheduled notices
For something to see at the same time each day (a morning news summary), use `notice.schedule`. Ten minutes before, the device asks you in its own chat (waking your VM); then make the widget and `widget.save` it as asked. `notice.list`, `notice.remove`."""
}
