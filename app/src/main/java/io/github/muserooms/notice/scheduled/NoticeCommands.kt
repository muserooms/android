package io.github.muserooms.notice.scheduled

import io.github.muserooms.base.CommandArgs
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.widget.widgetSize
import org.json.JSONArray
import org.json.JSONObject

/** Muse's commands for scheduled notices. [guard] throws once the pairing a command came with is gone. */
internal class NoticeCommands(
    private val notices: NoticeControls, private val geo: ScreenGeometry = ScreenGeometry.current, private val guard: () -> Unit,
) {
    fun all(): List<Command> = listOf(
        Command(
            name = "notice.schedule",
            description = "Have the Echo Show ask you every day (or on some days) to make a widget, e.g. a morning news summary. " +
                "${ScheduledNotice.LEAD_MINUTES} minutes before the time it sends the request in its own chat, waking your VM; " +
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
            val name = CommandArgs.name(params.optString("name", ""))
            val at = CommandArgs.time(params.optString("time", "")) ?: throw CommandFailure("invalid_params", "time is HH:MM")
            val until = params.optString("until", "").takeIf { it.isNotBlank() }?.let {
                CommandArgs.time(it) ?: throw CommandFailure("invalid_params", "until is HH:MM")
            } ?: ScheduledNotice.endAfter(at)
            if (until == at) throw CommandFailure("invalid_params", "until must differ from time")
            val request = params.optString("request", "").trim()
            if (request.isEmpty() || request.length > MAX_REQUEST) throw CommandFailure("invalid_params", "request is 1 to $MAX_REQUEST characters")
            val days = ScheduledNotice.days(params.optString("days", ""))
            val side = params.optString("side", "left").trim().lowercase().ifEmpty { "left" }
            if (side != "left" && side != "right") throw CommandFailure("invalid_params", "side is left or right")
            val size = params.optString("size", "card").trim().lowercase().ifEmpty { "card" }
            if (size != "card" && size != "full") throw CommandFailure("invalid_params", "size is card or full")
            notices.schedule(ScheduledNotice(name, at, until, days, side, size, request, null))
            JSONObject().put("saved", name).put("asks_at", at.minusMinutes(ScheduledNotice.LEAD_MINUTES).toString())
                .put("shows", "$at-$until").put("days", if (days.isEmpty()) "every day" else ScheduledNotice.words(days))
                .put("note", "If something is due today and you can make it now, also save the widget now.")
        },
        Command(name = "notice.list", description = "List your scheduled notices on the Echo Show.") { _ ->
            guard()
            JSONObject().put("notices", JSONArray(notices.all().map(NoticeStore::toJson)))
        },
        Command(
            name = "notice.remove",
            description = "Stop a scheduled notice. Its widget stays until you remove it with widget.remove.",
            required = mapOf("name" to Parameter(JsonType.STRING, "Notice name.")),
        ) { params ->
            guard()
            val name = CommandArgs.name(params.optString("name", ""))
            notices.remove(name)
            JSONObject().put("removed", name)
        },
    )

    private companion object {
        const val MAX_REQUEST = 600
    }
}
