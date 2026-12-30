package io.github.muserooms.service

import android.content.Context
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Quick actions: "Hey Muse" and then only a set phrase runs something on the device and
 * closes the call, so no conversation card opens. Three kinds, tried in this order:
 * phrases the owner registered through Muse (quick.add), the music controls ([QuickMusic]),
 * and showing or closing a widget by what it is about ("天気予報を表示して", "ウィジェット閉じて").
 */
object QuickActions {
    /** One step of a registered action: a device command and its parameters. */
    data class Step(val command: String, val params: JSONObject)
    data class Action(val phrase: String, val steps: List<Step>)

    /** What a phrase asks for, ready to run. */
    sealed class Match {
        data class Steps(val label: String, val steps: List<Step>) : Match()
    }

    /** A saved widget as the matcher sees it: its name and what the owner calls it. */
    data class WidgetRef(val name: String, val words: List<String> = emptyList())

    /**
     * The phrases that work without registering, each with a key the owner can switch off in
     * the settings: music.next and the other music controls, widget.any ("ウィジェット表示して"),
     * widget.hide, and widget:NAME for each saved widget.
     */
    val musicKeys = listOf("music.next", "music.previous", "music.play", "music.pause", "music.restart", "music.show_queue")
    const val VOLUME_KEY = "volume"
    const val BRIGHTNESS_KEY = "brightness"
    const val WIDGET_ANY = "widget.any"
    const val WIDGET_HIDE = "widget.hide"
    fun widgetKey(name: String) = "widget:$name"
    private val _off = MutableStateFlow<Set<String>>(emptySet())
    /** The built-in phrases the owner switched off. */
    val off: StateFlow<Set<String>> = _off

    fun setBuiltIn(key: String, on: Boolean) {
        _off.value = if (on) _off.value - key else _off.value + key
        prefs?.edit()?.putStringSet("off", _off.value)?.apply()
    }
    private fun builtInOn(key: String) = key !in _off.value

    /** Commands a registered action may use: run in order after hangup. */
    val allowed = setOf(
        "media.play", "media.pause", "media.next", "media.previous", "media.restart", "media.show_queue",
        "audio.set_volume", "display.set_brightness", "widget.show", "widget.hide",
        "audio.volume_up", "audio.volume_down", "display.brightness_up", "display.brightness_down",
    ) + HomeAssistant.commands
    private const val MAX_ACTIONS = 100
    private const val MAX_STEPS = 5
    private const val MAX_PHRASE = 24
    /** How long a widget asked for this way stays, unless the action says otherwise. */
    const val WIDGET_SECONDS = 60

    private val _actions = MutableStateFlow<List<Action>>(emptyList())
    val actions: StateFlow<List<Action>> = _actions
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled
    private var file: File? = null
    private var prefs: android.content.SharedPreferences? = null

    fun load(ctx: Context) {
        prefs = ctx.getSharedPreferences("quick_actions", Context.MODE_PRIVATE).also {
            _enabled.value = it.getBoolean("enabled", true)
            _off.value = it.getStringSet("off", emptySet()).orEmpty().toSet()
        }
        val f = File(ctx.filesDir, "quick-actions.json").also { file = it }
        _actions.value = runCatching { parse(JSONArray(f.readText())) }.getOrDefault(emptyList())
    }

    /** The owner's registered phrases go with the owner (a new pairing starts empty). */
    fun forget() {
        file?.delete()
        _actions.value = emptyList()
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs?.edit()?.putBoolean("enabled", on)?.apply()
    }

    fun remove(phrase: String): Boolean {
        val key = key(phrase)
        val before = _actions.value
        val after = before.filterNot { key(it.phrase) == key }
        if (after.size == before.size) return false
        save(after)
        return true
    }

    private fun save(list: List<Action>) {
        _actions.value = list
        val json = JSONArray()
        list.forEach { a ->
            json.put(JSONObject().put("phrase", a.phrase).put("steps", JSONArray().apply {
                a.steps.forEach { put(JSONObject().put("command", it.command).put("params", it.params)) }
            }))
        }
        file?.let { f -> runCatching { f.writeText(json.toString()) } }
    }

    internal fun parse(json: JSONArray): List<Action> = (0 until json.length()).mapNotNull { i ->
        val o = json.optJSONObject(i) ?: return@mapNotNull null
        val phrase = o.optString("phrase").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val steps = o.optJSONArray("steps")?.let { arr ->
            (0 until arr.length()).mapNotNull { j ->
                val s = arr.optJSONObject(j) ?: return@mapNotNull null
                val command = s.optString("command").trim()
                if (command !in allowed) return@mapNotNull null
                val params = s.optJSONObject("params") ?: JSONObject()
                if (command in HomeAssistant.commands && !validHomeParams(params)) return@mapNotNull null
                Step(command, params)
            }
        }.orEmpty()
        if (steps.isEmpty()) null else Action(phrase, steps)
    }

    private fun validHomeParams(params: JSONObject) =
        params.length() == 1 && HomeAssistant.validEntity(params.optString("entity"))

    // ---- Matching ----

    private val tails = listOf("お願いします", "お願い", "ください", "ちょうだい", "して", "です", "ね", "よ")

    /** Words for what a widget is about, and parts of a widget name they stand for. One list for each language. */
    private val japaneseTopics = mapOf(
        "天気" to listOf("weather", "tenki"), "天気予報" to listOf("weather", "tenki"), "週間天気" to listOf("weather"),
        "予報" to listOf("weather", "forecast"), "気温" to listOf("weather", "temp"), "雨" to listOf("rain", "weather"),
        "ニュース" to listOf("news"), "予定" to listOf("calendar", "schedule", "agenda"),
        "カレンダー" to listOf("calendar"), "スケジュール" to listOf("schedule", "calendar"),
        "時計" to listOf("clock"), "株" to listOf("stock"), "株価" to listOf("stock"), "為替" to listOf("fx", "currency", "rate"),
        "電車" to listOf("train", "transit"), "運行" to listOf("train", "transit"), "ゴミ" to listOf("garbage", "trash"),
        "ごみ" to listOf("garbage", "trash"), "献立" to listOf("menu", "recipe"), "レシピ" to listOf("recipe"),
        "メモ" to listOf("memo", "note"), "やること" to listOf("todo", "task"), "タスク" to listOf("task", "todo"),
    )
    private val englishTopics = mapOf(
        "weather" to listOf("weather"), "forecast" to listOf("weather", "forecast"), "news" to listOf("news"),
        "calendar" to listOf("calendar"), "schedule" to listOf("schedule", "calendar"), "clock" to listOf("clock"),
        "train" to listOf("train"), "stocks" to listOf("stock"), "todo" to listOf("todo", "task"),
    )
    private val simplifiedTopics = mapOf(
        "天气" to listOf("weather"), "天气预报" to listOf("weather", "forecast"), "新闻" to listOf("news"),
        "日程" to listOf("schedule", "calendar", "agenda"), "日历" to listOf("calendar"), "时钟" to listOf("clock"),
        "股票" to listOf("stock"), "汇率" to listOf("fx", "currency", "rate"), "备忘录" to listOf("memo", "note"),
        "待办事项" to listOf("todo", "task"), "菜谱" to listOf("recipe", "menu"),
    )
    private val traditionalTopics = mapOf(
        "天氣" to listOf("weather"), "天氣預報" to listOf("weather", "forecast"), "新聞" to listOf("news"),
        "行程" to listOf("schedule", "calendar", "agenda"), "行事曆" to listOf("calendar"), "時鐘" to listOf("clock"),
        "股票" to listOf("stock"), "匯率" to listOf("fx", "currency", "rate"), "備忘錄" to listOf("memo", "note"),
        "待辦事項" to listOf("todo", "task"), "食譜" to listOf("recipe", "menu"),
    )
    private val topics = japaneseTopics + englishTopics + simplifiedTopics + traditionalTopics

    /**
     * What to say for a widget: what the owner calls it, else a topic word its name holds, in the language of the
     * screen (ニュース for morning-news).
     */
    fun spokenName(w: WidgetRef, locale: Locale): String? {
        val words = when (locale.language) {
            "ja" -> japaneseTopics
            "zh" -> if (android.icu.util.ULocale.addLikelySubtags(android.icu.util.ULocale.forLocale(locale)).script == "Hant") traditionalTopics else simplifiedTopics
            else -> englishTopics
        }
        return w.words.firstOrNull() ?: words.entries.firstOrNull { (_, keys) -> keys.any { w.name.contains(it) } }?.key
    }

    /** [topics] as the spoken words arrive: normalised like them (ニュース reads ニュス). */
    private val normalTopics by lazy { topics.mapKeys { EndWords.normalise(it.key) } }

    /** The phrase as compared: letters and digits only, no polite tail. */
    internal fun key(text: String): String {
        var t = QuickMusic.stripWake(EndWords.normalise(text))
        for (tail in tails) if (t.length > tail.length && t.endsWith(tail)) { t = t.removeSuffix(tail); break }
        return t
    }

    /**
     * What [said] asks for, when it is only a quick action. [musicActive]: the phone's music
     * can be controlled. [widgets]: the saved widget names, newest last.
     */
    fun match(said: String, musicActive: Boolean, widgets: List<WidgetRef>): Match? {
        if (!_enabled.value) return null
        val k = key(said)
        if (k.isEmpty()) return null
        _actions.value.firstOrNull { key(it.phrase) == k }?.let { return Match.Steps(it.phrase, it.steps) }
        return builtIn(said, musicActive, widgets.filter { builtInOn(widgetKey(it.name)) }, builtInOn(WIDGET_ANY), builtInOn(WIDGET_HIDE))
    }

    /** The built-in phrases: music controls and widgets, read by [QuickIntent] in any wording. */
    internal fun builtIn(said: String, musicActive: Boolean, widgets: List<WidgetRef>, anyOn: Boolean = true, hideOn: Boolean = true): Match? {
        val intent = QuickIntent.parse(said, widgets, normalTopics) ?: return null
        val command = intent.act.command
        return when (intent.act) {
            QuickIntent.Act.SHOW -> {
                // The built-in player, unless a saved widget has its name: only with music to play.
                if (intent.widget == WidgetControls.PLAYER && widgets.none { it.name == WidgetControls.PLAYER } &&
                    !(musicActive && builtInOn(widgetKey(WidgetControls.PLAYER)))) return null
                val name = intent.widget ?: widgets.lastOrNull()?.name?.takeIf { anyOn } ?: return null
                Match.Steps(command, listOf(Step(command, JSONObject().put("name", name))))
            }
            QuickIntent.Act.HIDE -> if (hideOn) Match.Steps(command, listOf(Step(command, JSONObject()))) else null
            QuickIntent.Act.VOLUME_UP, QuickIntent.Act.VOLUME_DOWN ->
                if (builtInOn(VOLUME_KEY)) Match.Steps(command, listOf(Step(command, JSONObject().put("small", intent.small)))) else null
            QuickIntent.Act.BRIGHTER, QuickIntent.Act.DARKER ->
                if (builtInOn(BRIGHTNESS_KEY)) Match.Steps(command, listOf(Step(command, JSONObject().put("small", intent.small)))) else null
            else -> if (musicActive && builtInOn("music." + command.removePrefix("media."))) Match.Steps(command, listOf(Step(command, JSONObject()))) else null
        }
    }

    /** As [builtIn] for widgets only, on words already normalised; for tests. */
    internal fun widgetMatch(t0: String, widgets: List<WidgetRef>, anyOn: Boolean = true, hideOn: Boolean = true): Match? =
        (builtIn(t0, musicActive = false, widgets = widgets, anyOn = anyOn, hideOn = hideOn) as? Match.Steps)
            ?.takeIf { it.steps.all { s -> s.command.startsWith("widget.") } }

    // ---- Muse's commands ----

    fun commands(guard: () -> Unit): List<Command> = listOf(
        Command(
            name = "quick.add",
            description = "Register a quick action: when the owner says \"Hey Muse\" and then only this phrase, the device runs the steps and closes the call at once, without the conversation. " +
                "Steps run in order; commands allowed: ${allowed.joinToString()}. Home Assistant steps require only params.entity (domain.object_id, e.g. light.living_room). The owner sets the URL and token in Settings. Never ask for a token. The same phrase replaces the old one. " +
                "Music controls (次の曲, 止めて) and showing a widget by its words (天気予報を表示して) work without registering. " +
                "Register on your own when the owner asks for the same simple thing a second time, then tell them in one line: 次からは「Hey Muse、おやすみ」でできるよ.",
            required = mapOf(
                "phrase" to Parameter(JsonType.STRING, "What the owner says after Hey Muse, e.g. おやすみ (up to $MAX_PHRASE characters)."),
                "steps" to Parameter(JsonType.ARRAY, "Up to $MAX_STEPS objects {\"command\": name, \"params\": {...}}, e.g. [{\"command\":\"media.pause\"},{\"command\":\"display.set_brightness\",\"params\":{\"percent\":10}}]. widget.show takes name (${WidgetControls.PLAYER}: the music player) and seconds (default $WIDGET_SECONDS); audio.volume_up/down and display.brightness_up/down step from where it is (small: true for a little)."),
            ),
        ) { params ->
            guard()
            val phrase = params.optString("phrase").trim()
            if (key(phrase).isEmpty() || phrase.length > MAX_PHRASE) throw CommandFailure("invalid_params", "phrase must be 1 to $MAX_PHRASE characters")
            val raw = params.optJSONArray("steps") ?: throw CommandFailure("invalid_params", "steps must be an array")
            if (raw.length() !in 1..MAX_STEPS) throw CommandFailure("invalid_params", "give 1 to $MAX_STEPS steps")
            val steps = (0 until raw.length()).map { i ->
                val s = raw.optJSONObject(i) ?: throw CommandFailure("invalid_params", "each step is an object")
                val command = s.optString("command").trim()
                if (command !in allowed) throw CommandFailure("invalid_params", "$command is not allowed; use one of ${allowed.joinToString()}")
                val p = s.optJSONObject("params") ?: JSONObject()
                if (command in HomeAssistant.commands && !validHomeParams(p)) {
                    throw CommandFailure("invalid_params", "$command requires only entity in domain.object_id format")
                }
                if (command == "widget.show" && p.optString("name") != WidgetControls.PLAYER && WidgetControls.widgets.value.none { it.name == p.optString("name") }) {
                    throw CommandFailure("not_found", "No widget named ${p.optString("name")}")
                }
                if ((command == "audio.set_volume" || command == "display.set_brightness") && p.optInt("percent", -1) !in 0..100) {
                    throw CommandFailure("invalid_params", "$command needs percent from 0 to 100")
                }
                Step(command, p)
            }
            val k = key(phrase)
            val rest = _actions.value.filterNot { key(it.phrase) == k }
            if (rest.size >= MAX_ACTIONS) throw CommandFailure("invalid_params", "up to $MAX_ACTIONS quick actions; remove one first")
            save(rest + Action(phrase, steps))
            JSONObject().put("saved", phrase).put("steps", steps.size).put("enabled", _enabled.value)
        },
        Command(
            name = "quick.list",
            description = "List the registered quick actions and whether quick actions are on (the owner switches them in the settings).",
        ) {
            guard()
            JSONObject().put("enabled", _enabled.value).put("actions", JSONArray().apply {
                _actions.value.forEach { a ->
                    put(JSONObject().put("phrase", a.phrase).put("steps", JSONArray().apply {
                        a.steps.forEach { put(JSONObject().put("command", it.command).put("params", it.params)) }
                    }))
                }
            })
        },
        Command(
            name = "quick.remove",
            description = "Remove a registered quick action by its phrase.",
            required = mapOf("phrase" to Parameter(JsonType.STRING, "The phrase as registered.")),
        ) { params ->
            guard()
            val phrase = params.optString("phrase").trim()
            if (!remove(phrase)) throw CommandFailure("not_found", "No quick action for $phrase")
            JSONObject().put("removed", phrase)
        },
    )
}
