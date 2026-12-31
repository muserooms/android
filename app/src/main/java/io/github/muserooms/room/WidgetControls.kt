package io.github.muserooms.room

import android.content.Context
import android.util.Log
import io.github.muserooms.R
import io.github.muserooms.base.CommandArgs
import io.github.muserooms.base.QuickStep
import io.github.muserooms.base.becomes
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.music.BluetoothMusic
import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A small card Muse made, shown under the clock on standby. */
data class Widget(
    val name: String, val file: File, val html: Boolean, val from: LocalTime?, val to: LocalTime?, val stamp: Long,
    /** On the right of Muse, with the clock; else on the left. */
    val right: Boolean = false,
    /** The whole side column (448x360 on a 960x480 screen, under the Muse mark) in place of the clock, else a card under it. */
    val full: Boolean = false,
    /** A folder unpacked from a zip: [file] is its index.html, beside its scripts, styles and data. */
    val bundle: Boolean = false,
    /** The outside hosts this widget asked for, and the owner's answers. Nothing else is reachable. */
    val hosts: WidgetHosts = WidgetHosts(),
    /** What the owner calls it, e.g. 天気予報: "Hey Muse, 天気予報を表示して" shows it (a quick action). */
    val words: List<String> = emptyList(),
) {
    /** Whether the daily window holds [now]; a window may run past midnight. */
    fun scheduledAt(now: LocalTime): Boolean {
        val f = from ?: return false
        val t = to ?: return false
        return if (f <= t) now >= f && now < t else now >= f || now < t
    }
}

/**
 * Widgets: fixed-size cards (HTML or a picture) Muse makes on its VM and saves here. Each
 * shows in its daily time window, or right away for a while when Muse calls widget.show.
 * One shows at a time, and Muse steps aside on the scene to make room for it.
 */
object WidgetControls {
    const val FOLDER = "widgets"
    private const val MAX_HTML = 2 * 1024 * 1024
    private const val MAX_IMAGE = 4 * 1024 * 1024
    private const val MAX_WIDGETS = 12
    private const val MAX_MINUTES = 720
    private val HTML_EXT = setOf("html", "htm")
    private const val MAX_ZIP = 4 * 1024 * 1024
    private const val MAX_UNZIPPED = 12L * 1024 * 1024
    private const val MAX_ENTRIES = 100
    private const val MAX_DATA = 256 * 1024
    const val DATA_FILE = "data.json"

    private val _widgets = MutableStateFlow<List<Widget>>(emptyList())
    val widgets: StateFlow<List<Widget>> = _widgets

    /** The widget Muse asked to show now, until [until] (epoch ms). */
    data class Shown(val name: String, val until: Long)
    private val _shown = MutableStateFlow<Shown?>(null)
    /** Whether a call is on; set by the runtime. A widget shown in a call is brief by default. */
    @Volatile var inCall: () -> Boolean = { false }
    const val CALL_SECONDS = 30
    /** The phone's music player, drawn by the app: shown like a widget, but not saved. */
    const val PLAYER = "music_player"
    const val MAX_SECONDS = 600

    /** Hides the widget shown by widget.show, e.g. when the owner taps it away. */
    fun hideShown() { _shown.value = null }

    /** Shows a saved widget for [seconds], as widget.show does; false when there is none by [name]. */
    fun showFor(name: String, seconds: Int): Boolean {
        if (_widgets.value.none { it.name == name }) return false
        _shown.value = Shown(name, System.currentTimeMillis() + seconds * 1000L)
        return true
    }
    val shown: StateFlow<Shown?> = _shown
    private var dir: File? = null

    fun load(ctx: Context) {
        dir = File(ctx.filesDir, FOLDER).also { it.mkdirs() }
        reload()
    }

    /** Tests use a temp folder in place of the app's own. */
    internal fun attachDirForTest(d: File?) {
        dir = d
        if (d != null) reload() else _widgets.value = emptyList()
    }

    /** Reads the folder again, e.g. when a widget's files went missing under the screen. */
    fun refresh() = reload()

    private fun reload() {
        val d = dir ?: return
        _widgets.value = d.listFiles()?.filter { !it.name.startsWith(".") }?.mapNotNull { f ->
            val bundle = f.isDirectory
            val name = if (bundle) f.name else f.nameWithoutExtension
            val page = if (bundle) File(f, "index.html").takeIf { it.isFile } ?: return@mapNotNull null
                else f.takeIf { it.extension.lowercase() in HTML_EXT + CommandArgs.IMAGE_EXT } ?: return@mapNotNull null
            val metaFile = File(d, "$name.json")
            val meta = metaFile.takeIf { it.exists() }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
            // A new data.json or a new answer about hosts changes the stamp too, so the screen reloads the page.
            val stamp = maxOf(if (bundle) maxOf(page.lastModified(), File(f, DATA_FILE).lastModified()) else page.lastModified(), metaFile.lastModified())
            Widget(name, page, bundle || page.extension.lowercase() in HTML_EXT,
                meta?.optString("from")?.let(::parseTime), meta?.optString("to")?.let(::parseTime), stamp,
                meta?.optString("side") == "right", meta?.optString("size") == "full", bundle,
                WidgetHosts.fromJson(meta?.optJSONObject("hosts")), parseWords(meta?.opt("words")))
        }?.sortedBy { it.name } ?: emptyList()
    }

    /**
     * The owner's answer about [hosts] for one widget, from the screen: for good, or with [once]
     * until Muse saves the widget again. The page reloads with the new list.
     */
    fun decideHosts(name: String, hosts: Collection<String>, allow: Boolean, once: Boolean = false) {
        val d = dir ?: return
        val metaFile = File(d, "$name.json")
        synchronized(metaLock) {
            val meta = runCatching { JSONObject(metaFile.readText()) }.getOrNull() ?: return
            val asked = WidgetHosts.fromJson(meta.optJSONObject("hosts"))
            val next = if (allow && once) asked.allowOnce(hosts) else asked.decide(hosts, allow)
            // The screen asks again next time if this could not be kept.
            runCatching { writeMeta(metaFile, meta.put("hosts", next.toJson())) }
        }
        reload()
    }

    /** Guards each read-change-write of a widget's meta file: the screen and Muse both change it. */
    private val metaLock = Any()

    /** Writes a meta file through a temp file, so a crash on the way never leaves half a JSON. */
    private fun writeMeta(file: File, meta: JSONObject) {
        val tmp = File(file.parentFile, ".${file.name}.tmp")
        tmp.writeText(meta.toString())
        if (!tmp.becomes(file)) {
            tmp.delete()
            throw CommandFailure("failed", "Could not save the widget")
        }
    }

    /** Removes every saved form of a widget: a single file, an unpacked folder, or both. */
    private fun deleteWidget(d: File, name: String, keepMeta: Boolean): Boolean =
        d.listFiles()?.filter { (it.isDirectory && it.name == name) || (it.isFile && it.nameWithoutExtension == name && (!keepMeta || it.extension != "json")) }
            ?.map { it.deleteRecursively() }?.any { it } == true

    /**
     * Unpacks a widget zip into a fresh hidden folder in [d]. Refuses paths that climb out, too
     * many files or too many bytes, and a zip without index.html; a zip of one folder is
     * unpacked from inside that folder.
     */
    internal fun unpack(zip: File, d: File): File {
        val out = File(d, ".incoming-dir-${System.nanoTime()}")
        val root = out.canonicalFile
        try {
            var count = 0
            var total = 0L
            java.util.zip.ZipInputStream(zip.inputStream().buffered()).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (++count > MAX_ENTRIES) throw CommandFailure("too_many_files", "Up to $MAX_ENTRIES files in a widget zip")
                    val target = File(root, e.name).canonicalFile
                    if (!target.path.startsWith(root.path + File.separator)) throw CommandFailure("invalid_zip", "A path in the zip leaves its folder")
                    if (e.isDirectory) { target.mkdirs(); continue }
                    target.parentFile?.mkdirs()
                    target.outputStream().use { o ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = zin.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_UNZIPPED) throw CommandFailure("too_large", "The widget unpacks to more than ${MAX_UNZIPPED / (1024 * 1024)} MiB")
                            o.write(buf, 0, n)
                        }
                    }
                }
            }
            if (!File(root, "index.html").isFile) {
                val only = root.listFiles()?.singleOrNull()?.takeIf { it.isDirectory && File(it, "index.html").isFile }
                    ?: throw CommandFailure("no_index", "The zip needs an index.html at its top")
                val lifted = File(d, ".incoming-dir-${System.nanoTime()}")
                if (!only.renameTo(lifted)) throw CommandFailure("failed", "Could not unpack the widget")
                root.deleteRecursively()
                return lifted
            }
            return root
        } catch (e: CommandFailure) {
            out.deleteRecursively(); throw e
        } catch (e: java.util.zip.ZipException) {
            out.deleteRecursively(); throw CommandFailure("invalid_zip", "Could not read the zip")
        } catch (e: Exception) {
            out.deleteRecursively(); throw CommandFailure("failed", "Could not unpack the widget")
        }
    }

    /** Replaces data.json in a zip widget; the screen reloads the page if it is up. */
    private suspend fun saveData(session: LinkSession, params: JSONObject, guard: () -> Unit): JSONObject {
        val name = checkName(params.optString("name", ""))
        val path = RoomControls.checkPath(params.optString("path", ""))
        if (!path.lowercase().endsWith(".json")) throw CommandFailure("unsupported", "Data is a .json file")
        val d = dir ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        val folder = File(d, name)
        if (_widgets.value.none { it.name == name && it.bundle } || !folder.isDirectory) {
            throw CommandFailure("not_found", "No zip widget named $name; data goes into a widget saved from a zip")
        }
        val got = VmFiles.fetch(session, path, MAX_DATA, d, "json")
        val tmp = got.file
        withContext(Dispatchers.IO) {
            try {
                guard()
                val text = tmp.readText()
                val t = text.trimStart()
                if (t.startsWith("[")) JSONArray(text) else JSONObject(text)
            } catch (e: CommandFailure) {
                tmp.delete(); throw e
            } catch (e: Throwable) {
                tmp.delete(); throw CommandFailure("invalid_json", "The data is not valid JSON")
            }
            if (!tmp.becomes(File(folder, DATA_FILE))) { tmp.delete(); throw CommandFailure("failed", "Could not save the data") }
        }
        reload()
        if (inCall()) _shown.value = Shown(name, System.currentTimeMillis() + CALL_SECONDS * 1000L)
        return JSONObject().put("saved", "$name/$DATA_FILE").put("bytes", got.size).put("shown_in_call", inCall())
    }

    /** The widget to show at [nowMs]: one Muse just asked for, else the first whose window is open. */
    fun current(nowMs: Long, now: LocalTime): Widget? {
        val list = _widgets.value
        _shown.value?.let { s ->
            if (nowMs < s.until) list.firstOrNull { it.name == s.name }?.let { return it }
            // Only the one whose time is over: Muse may be showing another in this very moment.
            else _shown.compareAndSet(s, null)
        }
        return list.firstOrNull { it.scheduledAt(now) }
    }

    /** The widgets on one side, a stack the owner flips through with a vertical swipe. */
    fun stack(right: Boolean): List<Widget> = _widgets.value.filter { it.right == right }

    /**
     * The widget for one side, when the owner taps that side of the screen: the one asked
     * for or scheduled there now, else the one on that side saved last.
     */
    fun forSide(right: Boolean, nowMs: Long, now: LocalTime): Widget? {
        current(nowMs, now)?.takeIf { it.right == right }?.let { return it }
        val side = _widgets.value.filter { it.right == right }
        return side.firstOrNull { it.scheduledAt(now) } ?: side.maxByOrNull { it.stamp }
    }

    /** Shows a saved widget from an adb broadcast, for checking the screen without Muse. */
    fun showLocally(name: String, minutes: Int): String {
        if (name == PLAYER) return if (minutes <= 0) { BluetoothMusic.hidePlayer(); "OK: hidden" }
            else if (BluetoothMusic.showPlayer()) "OK: showing $name" else "ERROR: no phone is connected for music"
        if (_widgets.value.none { it.name == name }) return "ERROR: no widget named $name"
        if (minutes <= 0) { _shown.value = null; return "OK: hidden" }
        _shown.value = Shown(name, System.currentTimeMillis() + minutes * 60_000L)
        return "OK: showing $name"
    }

    private const val MAX_WORDS = 10
    private const val MAX_WORD = 16
    /** Muse knows what the owner may call it; the app does not guess. */
    private const val NO_WORDS = "This widget has no words, so only you can show it when the owner asks. Give it some with widget.words, and the device shows it at once."

    /** The owner's names for a widget, as widget.save and widget.words take them: a few short words. */
    internal fun parseWords(raw: Any?): List<String> {
        val arr = raw as? JSONArray ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { w -> w.isNotEmpty() && w.length <= MAX_WORD } }
            .distinct().take(MAX_WORDS)
    }

    private fun parseTime(raw: String): LocalTime? = CommandArgs.time(raw)

    private fun checkName(raw: String): String = CommandArgs.name(raw)

    /** A widget's page size in CSS px, e.g. "448x280" (on a 960x480 screen). */
    internal fun cssSize(geo: ScreenGeometry, full: Boolean): String = geo.widgetCss(full).let { (w, h) -> "${w}x$h" }

    /** How long a widget asked for in a quick action stays, unless the action says otherwise. */
    const val QUICK_SECONDS = 60

    internal val quickSteps: List<QuickStep> = listOf(
        QuickStep("widget.show",
            check = { params ->
                val name = params.optString("name")
                if (name != PLAYER && _widgets.value.none { it.name == name }) throw CommandFailure("not_found", "No widget named $name")
            },
            label = { res, params ->
                res.getString(R.string.quick_step_widget, params.optString("name").let { if (it == PLAYER) res.getString(R.string.quick_player) else it })
            },
        ) { params ->
            val seconds = params.optInt("seconds", QUICK_SECONDS).coerceIn(5, 12 * 60 * 60)
            val name = params.optString("name")
            if (!showFor(name, seconds) && name == PLAYER) BluetoothMusic.showPlayer(seconds * 1000L)
        },
        QuickStep("widget.hide", label = { res, _ -> res.getString(R.string.quick_step_widget_hide) }) { hideShown(); BluetoothMusic.hidePlayer() },
    )

    /** [ran] hears widget.show and widget.hide after they ran, so a quick call can close. */
    fun commands(
        session: LinkSession,
        geo: ScreenGeometry = ScreenGeometry.current,
        ran: (String) -> Unit = {},
        guard: () -> Unit,
    ): List<Command> = listOf(
        Command(
            name = "widget.save",
            description = "Save a widget you made on this VM for the standby screen, under the clock " +
                "(${cssSize(geo, false)} card or ${cssSize(geo, true)} column): a zip with index.html at its top (up to 4 MiB), " +
                "one HTML file (2 MiB) or a PNG/JPEG/WebP. Give a daily window, or show it with widget.show. Same name updates it.",
            required = mapOf(
                "name" to Parameter(JsonType.STRING, "Widget name: lowercase letters, digits, - or _, up to 32 characters."),
                "path" to Parameter(JsonType.STRING, "File path on this VM, e.g. workspace/widgets/news.zip or workspace/widgets/weather.html."),
            ),
            optional = mapOf(
                "from" to Parameter(JsonType.STRING, "Daily start time, HH:MM (device local time)."),
                "to" to Parameter(JsonType.STRING, "Daily end time, HH:MM; may be past midnight."),
                "side" to Parameter(JsonType.STRING, "left (default; the owner swipes there) or right of you (shows only in its from/to window, since the right is the talk card); the clock moves to the same side."),
                "size" to Parameter(JsonType.STRING, "card (default, ${cssSize(geo, false)} under the clock) or full (${cssSize(geo, true)}, the whole side column under the Muse mark; the clock is hidden)."),
                "hosts" to Parameter(JsonType.ARRAY, "Outside hosts the page needs, e.g. [\"api.open-meteo.com\"] (HTTPS only, up to ${WidgetHosts.MAX_HOSTS}). " +
                    "Everything else is blocked. The owner is asked on the screen to allow each host for this widget; until then requests to it fail."),
                "words" to Parameter(JsonType.ARRAY, "What the owner may call it in their language, short forms too, e.g. [\"天気予報\",\"天気\"] (up to $MAX_WORDS, $MAX_WORD characters each). \"Hey Muse, 天気予報を表示して\" then shows it without a call. Always give them; kept when left out on an update."),
            ),
            timeoutMs = 120_000L,
        ) { params ->
            guard()
            save(session, params, guard, geo)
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
            saveData(session, params, guard)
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
            val name = checkName(params.optString("name", ""))
            val player = name == PLAYER && _widgets.value.none { it.name == name }
            if (!player && _widgets.value.none { it.name == name }) throw CommandFailure("not_found", "No widget named $name")
            val seconds = when {
                params.has("seconds") -> params.optInt("seconds", CALL_SECONDS).coerceIn(5, MAX_SECONDS)
                inCall() && !params.has("minutes") -> CALL_SECONDS
                else -> params.optInt("minutes", 10).coerceIn(1, MAX_MINUTES) * 60
            }
            if (!player) _shown.value = Shown(name, System.currentTimeMillis() + seconds * 1000L)
            else if (!BluetoothMusic.showPlayer(seconds * 1000L)) throw CommandFailure("not_connected", "No phone is connected for music, so there is no player to show.")
            val word = if (player) emptyList() else parseWords(JSONArray(listOf(params.optString("word"))))
            // It is on the screen already: a word that cannot be kept changes nothing about that.
            if (word.isNotEmpty()) try {
                setWords(name) { (it + word).distinct().take(MAX_WORDS) }
            } catch (e: Exception) {
                e.throwIfStopped()
                Log.w("MuseRooms", "A widget's word is not kept: ${e.javaClass.simpleName}")
            }
            ran("widget.show")
            JSONObject().put("showing", name).put("seconds", seconds).apply {
                if (!player && _widgets.value.any { it.name == name && it.words.isEmpty() }) put("note", NO_WORDS)
            }
        },
        Command(
            name = "widget.hide",
            description = "Hide the widget shown by widget.show, $PLAYER too. Scheduled widgets still show in their windows.",
        ) {
            guard()
            val was = _shown.value != null
            _shown.value = null
            BluetoothMusic.hidePlayer()
            ran("widget.hide")
            JSONObject().put("hidden", was)
        },
        Command(
            name = "widget.list",
            description = "List the saved widgets with their daily windows, and the one shown now.",
        ) {
            guard()
            val now = LocalTime.now()
            JSONObject().put("size", cssSize(geo, false)).put("widgets", JSONArray(_widgets.value.map {
                JSONObject().put("name", it.name).put("kind", if (it.bundle) "zip" else if (it.html) "html" else "image").put("side", if (it.right) "right" else "left").put("size", if (it.full) "full" else "card")
                    .put("from", it.from?.toString() ?: JSONObject.NULL).put("to", it.to?.toString() ?: JSONObject.NULL)
                    .put("hosts", it.hosts.report()).put("words", JSONArray(it.words))
            })).put("built_in", JSONArray(if (BluetoothMusic.state.value.active) listOf(PLAYER) else emptyList<String>())).put("showing", current(System.currentTimeMillis(), now)?.name ?: JSONObject.NULL)
        },
        Command(
            name = "widget.words",
            description = "Set what the owner calls a saved widget, e.g. [\"天気予報\",\"天気\"]: \"Hey Muse, 天気予報を表示して\" then shows it without a call. Give words to every widget that has none.",
            required = mapOf(
                "name" to Parameter(JsonType.STRING, "Widget name."),
                "words" to Parameter(JsonType.ARRAY, "Up to $MAX_WORDS words, $MAX_WORD characters each; an empty array clears them."),
            ),
        ) { params ->
            guard()
            val name = checkName(params.optString("name", ""))
            if (_widgets.value.none { it.name == name }) throw CommandFailure("not_found", "No widget named $name")
            val words = parseWords(params.opt("words"))
            setWords(name) { words }
            JSONObject().put("name", name).put("words", JSONArray(words))
        },
        Command(
            name = "widget.remove",
            description = "Delete a saved widget from the Echo Show.",
            required = mapOf("name" to Parameter(JsonType.STRING, "Widget name.")),
        ) { params ->
            guard()
            val name = checkName(params.optString("name", ""))
            val gone = dir?.let { deleteWidget(it, name, keepMeta = false) } == true
            _shown.value?.takeIf { it.name == name }?.let { _shown.compareAndSet(it, null) }
            reload()
            JSONObject().put("removed", gone)
        },
    )

    /** The words [name] has are now what [change] makes of them. */
    private suspend fun setWords(name: String, change: (List<String>) -> List<String>) {
        val d = dir ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        withContext(Dispatchers.IO) {
            val metaFile = File(d, "$name.json")
            synchronized(metaLock) {
                val meta = runCatching { JSONObject(metaFile.readText()) }.getOrNull() ?: JSONObject()
                val words = change(parseWords(meta.opt("words")))
                if (words.isEmpty()) meta.remove("words") else meta.put("words", JSONArray(words))
                writeMeta(metaFile, meta)
            }
        }
        reload()
    }

    private suspend fun save(session: LinkSession, params: JSONObject, guard: () -> Unit, geo: ScreenGeometry): JSONObject {
        val name = checkName(params.optString("name", ""))
        val path = RoomControls.checkPath(params.optString("path", ""))
        val ext = path.substringAfterLast('.', "").lowercase()
        val zip = ext == "zip"
        val html = ext in HTML_EXT
        if (!zip && !html && ext !in CommandArgs.IMAGE_EXT) throw CommandFailure("unsupported", "Use a zip with index.html, an HTML page, or a PNG, JPEG or WebP picture")
        val fromRaw = params.optString("from", "")
        val toRaw = params.optString("to", "")
        val from = parseTime(fromRaw)
        val to = parseTime(toRaw)
        if ((fromRaw.isNotBlank() && from == null) || (toRaw.isNotBlank() && to == null) || ((from == null) != (to == null))) {
            throw CommandFailure("invalid_params", "Give both from and to as HH:MM, or neither")
        }
        // Such a window holds no time at all: the widget would never show.
        if (from != null && from == to) throw CommandFailure("invalid_params", "from and to are the same time")
        val side = params.optString("side", "left").trim().lowercase().ifEmpty { "left" }
        if (side != "left" && side != "right") throw CommandFailure("invalid_params", "side is left or right")
        val size = params.optString("size", "card").trim().lowercase().ifEmpty { "card" }
        if (size != "card" && size != "full") throw CommandFailure("invalid_params", "size is card or full")
        val isFull = size == "full"
        val askedHosts = WidgetHosts.parse(params.opt("hosts"))
        if (askedHosts.isNotEmpty() && !zip && !html) throw CommandFailure("invalid_params", "hosts are for HTML and zip widgets")
        // A picture is shown at the card's size in screen px; a page is laid out in CSS px.
        val (picW, picH) = geo.widgetPx(isFull)
        val d = dir ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        if (_widgets.value.none { it.name == name } && _widgets.value.size >= MAX_WIDGETS) {
            throw CommandFailure("full", "Up to $MAX_WIDGETS widgets; remove one first")
        }
        val got = VmFiles.fetch(session, path, if (zip) MAX_ZIP else if (html) MAX_HTML else MAX_IMAGE, d, ext)
        val tmp = got.file
        val info = withContext(Dispatchers.IO) {
            try { guard() } catch (e: Throwable) { tmp.delete(); throw e }
            val info = JSONObject()
            if (zip) {
                val folder = try { unpack(tmp, d) } finally { tmp.delete() }
                deleteWidget(d, name, keepMeta = true)
                if (!folder.renameTo(File(d, name))) { folder.deleteRecursively(); throw CommandFailure("failed", "Could not save the widget") }
                info.put("kind", "zip").put("files", File(d, name).walkTopDown().count { it.isFile })
            } else if (!html) {
                val (w, h) = try { Pictures.check(tmp) } catch (e: CommandFailure) { tmp.delete(); throw e }
                info.put("width", w).put("height", h)
                if (w * picH != h * picW) info.put("note", "Not ${picW}x$picH in shape; it is cropped to fit")
            }
            if (!zip) {
                deleteWidget(d, name, keepMeta = true)
                if (!tmp.becomes(File(d, "$name.$ext"))) { tmp.delete(); throw CommandFailure("failed", "Could not save the widget") }
            }
            val metaFile = File(d, "$name.json")
            val hosts = synchronized(metaLock) {
                val old = runCatching { JSONObject(metaFile.readText()) }.getOrNull()
                // Answers the owner gave this widget before stay for the hosts it still asks for.
                val hosts = WidgetHosts.fromJson(old?.optJSONObject("hosts")).requestAgain(askedHosts)
                val meta = JSONObject().put("side", side).put("size", size).put("hosts", hosts.toJson())
                val words = if (params.has("words")) parseWords(params.opt("words")) else parseWords(old?.opt("words"))
                if (words.isNotEmpty()) meta.put("words", JSONArray(words))
                if (from != null && to != null) meta.put("from", from.toString()).put("to", to.toString())
                writeMeta(metaFile, meta)
                hosts
            }
            info.put("hosts", hosts.report().apply {
                if (hosts.pending.isNotEmpty()) put("note", "The owner is asked on the screen to allow the pending hosts; requests to them fail until then")
            })
        }
        reload()
        // Made in a call: show it there now, briefly, beside the conversation.
        if (inCall()) _shown.value = Shown(name, System.currentTimeMillis() + CALL_SECONDS * 1000L)
        return info.put("saved", name).put("bytes", got.size).put("shown_in_call", inCall())
            .put("side", side).put("size", cssSize(geo, isFull)).put("window", if (from != null) "$from-$to daily" else "none: show it with widget.show")
    }

    /** The widgets guide for muserooms.guide, with this screen's sizes from [geo]. */
    fun guide(geo: ScreenGeometry = ScreenGeometry.current): String {
        val (cardW, cardH) = geo.widgetCss(full = false)
        val fullH = geo.widgetCss(full = true).second
        val (picW, picH) = geo.widgetPx(full = false)
        val picFullH = geo.widgetPx(full = true).second
        val ratio = String.format(java.util.Locale.ROOT, "%.2f", geo.density)
        return """
## Widgets on the screen
Small panels you make for the Echo Show home screen. The home screen rests in three places: left (the widgets), centre (just you) and right (the last conversation, a tap to talk); the owner swipes sideways to move, and a tap on you starts a call. Put widgets on the left (the default); one on the right shows only in its from/to window. In a call nothing shows by itself: a widget appears beside the conversation only when you save it (widget.save or widget.save_data) or call widget.show during that call, for 30 seconds or widget.show's seconds; the owner can tap it away.

### Size
- card: ${cardW}x$cardH px, under the clock. full: ${cardW}x$fullH px, the whole column (no clock).
- Design for exactly that box: no scrolling, no buttons, no hover. The owner reads it from about 2 m: body text 22 px or more, headings 28-36 px, at most about 6 short lines.
- The device puts frosted glass behind the box (a blur of the room under a light dark tint), rounds the corners (22 px) and draws a thin light frame. Leave the page background transparent, or a light tint (rgba about .1-.3 alpha), so the glass shows; a solid or heavy fill hides it. Keep text white with a soft text-shadow.

### Rendering (how the device draws your page)
- Engine: Android System WebView, Chromium 146, on a weak ARM GPU. Modern HTML, CSS (flex, grid, clamp, :has, container queries) and JavaScript (ES2023, fetch) work. No WebGL-heavy effects; keep animation to slow CSS fades.
- Viewport: the page is laid out at exactly $cardW CSS px wide and $cardH tall ($fullH for full): window.innerWidth/innerHeight report that, so design in CSS px at that size, and 100vw/100vh equal it. The device sets the viewport itself (your own viewport meta is removed) and scales the page to the card. devicePixelRatio reads about $ratio; ignore it.
- Fonts: only the system's: Noto Sans CJK JP for Japanese, Roboto for Latin (font-family: sans-serif). No web fonts. Emoji render as Noto Color Emoji.
- Not drawn: scrollbars, hover, focus rings; the page gets no touches (the owner's swipes flip the stack).

### Formats
- zip (best): index.html at the top, plus its own CSS, JS, images and data.json. Up to 4 MiB zipped, 12 MiB unzipped, 100 files.
- single-file HTML, or a PNG/JPEG picture at ${picW}x$picH or ${picW}x$picFullH.
- Pages run from the device: keep everything in the zip (no CDNs or web fonts). Use the system sans-serif font.

### Network
- A page reaches nothing outside by default. If it must fetch live data itself (for example weather from api.open-meteo.com), list the hosts in widget.save's `hosts`. The owner is asked on the screen to allow each one, for this widget only; widget.save and widget.list report allowed, pending and denied hosts.
- Only HTTPS (and WSS) to an allowed host works; local names and IP addresses are refused. Handle a failed fetch calmly (show the last data or a placeholder): a host may be pending or denied.
- WebRTC is not available, and each widget has its own storage.
- Prefer data.json with `widget.save_data` when you can fetch the data yourself: it needs no permission.

### Frame and data
Make the zip the frame (layout and style) and keep the content in data.json. index.html reads it with fetch('data.json'). Later, refresh only the data with `widget.save_data` (name, data as a JSON object up to 256 KiB); the page reloads by itself. Render a calm placeholder if a field is missing.

Template:
```html
<!doctype html><meta charset="utf-8">
<style>
html,body{margin:0;width:${cardW}px;height:${cardH}px;overflow:hidden}
body{background:rgba(20,28,48,.2);color:#fff;font:22px/1.35 sans-serif;text-shadow:0 1px 3px rgba(0,0,0,.4)}
h1{font-size:30px;margin:20px 24px 8px}
ul{margin:0 24px;padding-left:1em}
</style>
<h1 id="t"></h1><ul id="l"></ul>
<script>
fetch('data.json').then(r=>r.json()).then(d=>{
  t.textContent=d.title||'';
  l.innerHTML=(d.items||[]).slice(0,5).map(x=>'<li>'+x+'</li>').join('');
});
</script>
```
data.json: {"title":"Today's news","items":["...","...","..."]}

### Stack
Widgets on the same side form a stack, like on iPhone: the owner swipes up or down on the card to flip through them, and dots beside the card show where they are. After a minute untouched it goes back to the usual one for the time of day. So several widgets on the left are fine; give each one a clear job.

### When it shows
- `widget.save` with a daily from/to window (HH:mm) shows it at that time every day; without one it waits in the stack.
- `widget.show` shows one now for some minutes; `widget.hide` ends that.
- When the owner asked for one by a name it does not have yet, give that as `word` of `widget.show`: next time the device shows it at once, without you.
- `widget.list`, `widget.remove`. For content rebuilt every day at a set time (morning news, weather), use a notice (`muserooms.guide` topic notices): it asks you then and you send fresh data with `widget.save_data`.

### Good widgets
Things worth a glance at a time of day: today's weather, the day's plan, a countdown, a short news digest, a word for the day. One idea per widget. A soft, calm look that suits your scene; no bright full-white backgrounds, no flashing or fast animation (slow fades are fine)."""
    }
}
