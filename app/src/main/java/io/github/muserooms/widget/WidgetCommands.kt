package io.github.muserooms.widget

import android.util.Log
import io.github.muserooms.base.CommandArgs
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.files.Media
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.widget.WidgetControls.Companion.CALL_SECONDS
import io.github.muserooms.widget.WidgetControls.Companion.MAX_SECONDS
import io.github.muserooms.widget.WidgetControls.Companion.PLAYER
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject

/**
 * Muse's commands for widgets. [ran] hears widget.show and widget.hide after they ran, so a quick call can close;
 * [guard] throws once the pairing a command came with is gone.
 */
internal class WidgetCommands(
    private val widgets: WidgetControls, vm: VmFiles.Vm, private val music: MusicPlayer, private val geo: ScreenGeometry, media: Media,
    private val ran: (String) -> Unit, private val guard: () -> Unit,
) {
    private val intake = WidgetIntake(widgets, vm, geo, media, guard)

    fun all(): List<Command> = listOf(
        Command(
            name = "widget.save",
            description = "Save a widget you made on this VM for the standby screen, under the clock " +
                "(${geo.widgetSize(false)} card or ${geo.widgetSize(true)} column): a zip with index.html at its top (up to 4 MiB), " +
                "one HTML file (2 MiB) or a PNG/JPEG/WebP. Give a daily window, or show it with widget.show. Same name updates it.",
            required = mapOf(
                "name" to Parameter(JsonType.STRING, "Widget name: lowercase letters, digits, - or _, up to 32 characters."),
                "path" to Parameter(JsonType.STRING, "File path on this VM, e.g. workspace/widgets/news.zip or workspace/widgets/weather.html."),
            ),
            optional = mapOf(
                "from" to Parameter(JsonType.STRING, "Daily start time, HH:MM (device local time)."),
                "to" to Parameter(JsonType.STRING, "Daily end time, HH:MM; may be past midnight."),
                "side" to Parameter(JsonType.STRING, "left (default; the owner swipes there) or right of you (shows only in its from/to window, since the right is the talk card); the clock moves to the same side."),
                "size" to Parameter(JsonType.STRING, "card (default, ${geo.widgetSize(false)} under the clock) or full (${geo.widgetSize(true)}, the whole side column under the Muse mark; the clock is hidden)."),
                "hosts" to Parameter(JsonType.ARRAY, "Outside hosts the page needs, e.g. [\"api.open-meteo.com\"] (HTTPS only, up to ${WidgetHosts.MAX_HOSTS}). " +
                    "Everything else is blocked. The owner is asked on the screen to allow each host for this widget; until then requests to it fail."),
                "words" to Parameter(JsonType.ARRAY, "What the owner may call it in their language, short forms too, e.g. [\"天気予報\",\"天気\"] (up to ${WidgetForm.MAX_WORDS}, ${WidgetForm.MAX_WORD} characters each). \"Hey Muse, 天気予報を表示して\" then shows it without a call. Always give them; kept when left out on an update."),
            ),
            timeoutMs = 120_000L,
        ) { params ->
            guard()
            intake.save(params)
        },
        Command(
            name = "widget.save_data",
            description = "Replace data.json in a widget saved from a zip, without sending the zip again (JSON up to 256 KiB). " +
                "The page reads it with fetch('data.json'); it reloads on screen when the data changes.",
            required = mapOf(
                "name" to Parameter(JsonType.STRING, "Name of a widget saved from a zip."),
                "path" to Parameter(JsonType.STRING, "JSON file path on this VM, e.g. workspace/widgets/news-data.json."),
            ),
            timeoutMs = 60_000L,
        ) { params ->
            guard()
            intake.saveData(params)
        },
        Command(
            name = "widget.show",
            description = "Show a saved widget, or $PLAYER (the built-in player of the phone's music), on the Echo Show screen now, for a while, over any scheduled one. In a call it shows beside the conversation and closes after `seconds` (default $CALL_SECONDS); the owner can also tap it away.",
            required = mapOf("name" to Parameter(JsonType.STRING, "Widget name.")),
            optional = mapOf(
                "seconds" to Parameter(JsonType.INTEGER, "How long, 5 to $MAX_SECONDS seconds. Default in a call: $CALL_SECONDS."),
                "minutes" to Parameter(JsonType.INTEGER, "How long on the home screen, 1 to $MAX_MINUTES minutes; default 10. Ignored when seconds is given."),
                "word" to Parameter(JsonType.STRING, "What the owner just called it, when that names this widget (天気図, not それ) and is not in its words yet: the device adds it, and next time shows the widget at once without you."),
            ),
        ) { params ->
            guard()
            val name = CommandArgs.name(params.optString("name", ""))
            val player = name == PLAYER && widgets.widgets.value.none { it.name == name }
            if (!player && widgets.widgets.value.none { it.name == name }) throw CommandFailure("not_found", "No widget named $name")
            val seconds = when {
                params.has("seconds") -> params.optInt("seconds", CALL_SECONDS).coerceIn(5, MAX_SECONDS)
                widgets.inCall() && !params.has("minutes") -> CALL_SECONDS
                else -> params.optInt("minutes", 10).coerceIn(1, MAX_MINUTES) * 60
            }
            if (!player) widgets.showFor(name, seconds)
            else if (!music.showPlayer(seconds * 1000L)) throw CommandFailure("not_connected", "No phone is connected for music, so there is no player to show.")
            val word = if (player) emptyList() else WidgetForm.words(JSONArray(listOf(params.optString("word"))))
            // It is on the screen already: a word that cannot be kept changes nothing about that.
            if (word.isNotEmpty()) try {
                widgets.setWords(name) { (it + word).distinct().take(WidgetForm.MAX_WORDS) }
            } catch (e: Exception) {
                e.throwIfStopped()
                Log.w("MuseRooms", "A widget's word is not kept: ${e.javaClass.simpleName}")
            }
            ran("widget.show")
            JSONObject().put("showing", name).put("seconds", seconds).apply {
                if (!player && widgets.widgets.value.any { it.name == name && it.words.isEmpty() }) put("note", NO_WORDS)
            }
        },
        Command(
            name = "widget.hide",
            description = "Hide the widget shown by widget.show, $PLAYER too. Scheduled widgets still show in their windows.",
        ) {
            guard()
            val was = widgets.shown.value != null
            widgets.hideShown()
            music.hidePlayer()
            ran("widget.hide")
            JSONObject().put("hidden", was)
        },
        Command(
            name = "widget.list",
            description = "List the saved widgets with their daily windows, and the one shown now.",
        ) {
            guard()
            val now = LocalTime.now()
            JSONObject().put("size", geo.widgetSize(false)).put("widgets", JSONArray(widgets.widgets.value.map {
                JSONObject().put("name", it.name).put("kind", if (it.bundle) "zip" else if (it.html) "html" else "image").put("side", if (it.right) "right" else "left").put("size", if (it.full) "full" else "card")
                    .put("from", it.from?.toString() ?: JSONObject.NULL).put("to", it.to?.toString() ?: JSONObject.NULL)
                    .put("hosts", it.hosts.report()).put("words", JSONArray(it.words))
            })).put("built_in", JSONArray(if (music.state.value.active) listOf(PLAYER) else emptyList<String>())).put("showing", widgets.current(System.currentTimeMillis(), now)?.name ?: JSONObject.NULL)
        },
        Command(
            name = "widget.words",
            description = "Set what the owner calls a saved widget, e.g. [\"天気予報\",\"天気\"]: \"Hey Muse, 天気予報を表示して\" then shows it without a call. Give words to every widget that has none.",
            required = mapOf(
                "name" to Parameter(JsonType.STRING, "Widget name."),
                "words" to Parameter(JsonType.ARRAY, "Up to ${WidgetForm.MAX_WORDS} words, ${WidgetForm.MAX_WORD} characters each; an empty array clears them."),
            ),
        ) { params ->
            guard()
            val name = CommandArgs.name(params.optString("name", ""))
            if (widgets.widgets.value.none { it.name == name }) throw CommandFailure("not_found", "No widget named $name")
            val words = WidgetForm.words(params.opt("words"))
            widgets.setWords(name) { words }
            JSONObject().put("name", name).put("words", JSONArray(words))
        },
        Command(
            name = "widget.remove",
            description = "Delete a saved widget from the Echo Show.",
            required = mapOf("name" to Parameter(JsonType.STRING, "Widget name.")),
        ) { params ->
            guard()
            val name = CommandArgs.name(params.optString("name", ""))
            JSONObject().put("removed", widgets.remove(name))
        },
    )

    private companion object {
        const val MAX_MINUTES = 720
        /** Muse knows what the owner may call it; the app does not guess. */
        const val NO_WORDS = "This widget has no words, so only you can show it when the owner asks. Give it some with widget.words, and the device shows it at once."
    }
}
