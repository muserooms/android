package io.github.muserooms.room

import android.util.Log
import io.github.muserooms.base.CommandArgs
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.music.Music
import io.github.muserooms.room.WidgetControls.CALL_SECONDS
import io.github.muserooms.room.WidgetControls.MAX_SECONDS
import io.github.muserooms.room.WidgetControls.PLAYER
import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Muse's commands for widgets. [ran] hears widget.show and widget.hide after they ran, so a quick call can close;
 * [guard] throws once the pairing a command came with is gone.
 */
internal class WidgetCommands(
    private val widgets: WidgetControls, private val vm: VmFiles.Vm, private val geo: ScreenGeometry, private val media: SceneMedia,
    private val ran: (String) -> Unit, private val guard: () -> Unit,
) {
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
            save(params)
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
            saveData(params)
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
            else if (!Music.showPlayer(seconds * 1000L)) throw CommandFailure("not_connected", "No phone is connected for music, so there is no player to show.")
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
            Music.hidePlayer()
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
            })).put("built_in", JSONArray(if (Music.state.value.active) listOf(PLAYER) else emptyList<String>())).put("showing", widgets.current(System.currentTimeMillis(), now)?.name ?: JSONObject.NULL)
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

    private suspend fun save(params: JSONObject): JSONObject {
        val form = WidgetForm.of(params)
        val store = widgets.store()
        if (widgets.widgets.value.none { it.name == form.name } && widgets.widgets.value.size >= MAX_WIDGETS) {
            throw CommandFailure("full", "Up to $MAX_WIDGETS widgets; remove one first")
        }
        val got = VmFiles.fetch(vm, form.path, form.maxBytes, store.dir, form.ext)
        val info = withContext(Dispatchers.IO) { keep(form, got.file, store) }
        widgets.saved(form.name)
        return info.put("saved", form.name).put("bytes", got.size).put("shown_in_call", widgets.inCall())
            .put("side", if (form.right) "right" else "left").put("size", geo.widgetSize(form.full))
            .put("window", if (form.from != null) "${form.from}-${form.to} daily" else "none: show it with widget.show")
    }

    private fun keep(form: WidgetForm, file: File, store: WidgetStore): JSONObject {
        val info = try {
            guard()
            if (form.zip || form.html) JSONObject() else pictureInfo(file, form.full)
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
        if (form.zip) info.put("kind", "zip").put("files", store.putZip(form.name, file)) else store.putFile(form.name, file, form.ext)
        val hosts = store.putMeta(form)
        return info.put("hosts", hosts.report().apply {
            if (hosts.pending.isNotEmpty()) put("note", "The owner is asked on the screen to allow the pending hosts; requests to them fail until then")
        })
    }

    /** A picture is shown at the card's size in screen px; a page is laid out in CSS px. */
    private fun pictureInfo(file: File, full: Boolean): JSONObject {
        val (picW, picH) = geo.widgetPx(full)
        val (w, h) = media.picture(file)
        val info = JSONObject().put("width", w).put("height", h)
        if (w * picH != h * picW) info.put("note", "Not ${picW}x$picH in shape; it is cropped to fit")
        return info
    }

    /** Replaces data.json in a zip widget; the screen reloads the page if it is up. */
    private suspend fun saveData(params: JSONObject): JSONObject {
        val name = CommandArgs.name(params.optString("name", ""))
        val path = RoomControls.checkPath(params.optString("path", ""))
        if (!path.lowercase().endsWith(".json")) throw CommandFailure("unsupported", "Data is a .json file")
        val store = widgets.store()
        if (widgets.widgets.value.none { it.name == name && it.bundle } || !store.folder(name).isDirectory) {
            throw CommandFailure("not_found", "No zip widget named $name; data goes into a widget saved from a zip")
        }
        val got = VmFiles.fetch(vm, path, MAX_DATA, store.dir, "json")
        withContext(Dispatchers.IO) {
            try {
                guard()
                val text = got.file.readText()
                if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject(text)
            } catch (e: CommandFailure) {
                got.file.delete(); throw e
            } catch (e: Throwable) {
                got.file.delete(); throw CommandFailure("invalid_json", "The data is not valid JSON")
            }
            store.putData(name, got.file)
        }
        widgets.saved(name)
        return JSONObject().put("saved", "$name/${WidgetStore.DATA_FILE}").put("bytes", got.size).put("shown_in_call", widgets.inCall())
    }

    private companion object {
        const val MAX_WIDGETS = 12
        const val MAX_MINUTES = 720
        const val MAX_DATA = 256 * 1024
        /** Muse knows what the owner may call it; the app does not guess. */
        const val NO_WORDS = "This widget has no words, so only you can show it when the owner asks. Give it some with widget.words, and the device shows it at once."
    }
}
