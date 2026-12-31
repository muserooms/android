package io.github.muserooms.talk

import io.github.muserooms.room.WidgetControls
import io.github.muserooms.words.EndWords
import io.github.muserooms.words.SpokenWords
import io.github.muserooms.words.language.QuickWordList
import io.github.muserooms.words.language.SpokenLanguage

/**
 * Reads a short request as "what" and "do what", in any word order and in Japanese,
 * Chinese or English: 音楽ちょっと止めて, 暂停音乐, stop the music, 天気見せて, show me the weather. Every part of the
 * words must be a known word or a filler (particles, politeness, "the"); anything else (次の予定,
 * 天気を教えて) is not a quick action, so the conversation goes on and Muse answers. The words are in `words/language/`.
 */
internal object QuickIntent {
    enum class Act(val command: String) {
        NEXT("media.next"), PREVIOUS("media.previous"), PLAY("media.play"), PAUSE("media.pause"),
        RESTART("media.restart"), SHOW("widget.show"), HIDE("widget.hide"), QUEUE("media.show_queue"),
        VOLUME_UP("audio.volume_up"), VOLUME_DOWN("audio.volume_down"),
        BRIGHTER("display.brightness_up"), DARKER("display.brightness_down"),
    }

    /** What the words ask for: an act, for SHOW the widget (null: the newest), and whether only a little (ちょっと). */
    data class Intent(val act: Act, val widget: String? = null, val small: Boolean = false)

    private const val VOLUME = "#volume"
    private const val LIST = "#list"
    private const val LIGHT = "#light"
    private const val UP = "#up"
    private const val DOWN = "#down"

    private const val MUSIC = "#music"
    private const val WIDGET = "#widget"
    private const val PLAYER = "#player"

    private val directions: Map<String, String> = words { it.up }.associateWith { UP } + words { it.down }.associateWith { DOWN }

    private val acts: Map<String, Act> = buildMap {
        fun name(act: Act, group: (QuickWordList) -> List<String>) = words(group).forEach { put(it, act) }
        name(Act.NEXT) { it.next }
        name(Act.PREVIOUS) { it.previous }
        name(Act.RESTART) { it.restart }
        name(Act.PLAY) { it.play }
        name(Act.PAUSE) { it.pause }
        name(Act.SHOW) { it.show }
        name(Act.HIDE) { it.hide }
        name(Act.VOLUME_DOWN) { it.quieter }
        name(Act.BRIGHTER) { it.brighter }
        name(Act.DARKER) { it.darker }
    }
    private val musicWords = words { it.music }
    private val listWords = words { it.playlist }
    private val volumeWords = words { it.volume }
    private val lightWords = words { it.light }
    private val widgetWords = words { it.widget }
    /** 音楽のウィジェット means it too. */
    private val playerWords = words { it.player }
    private val fillers = words { it.fillers }

    // These are looked for in the words as they come.
    private val smallWords = SpokenLanguage.all.flatMap { it.quickWords.little }
    private val talkWords = SpokenLanguage.all.flatMap { it.quickWords.talk }
    private val talkWhole = Regex(SpokenLanguage.all.flatMap { it.quickWords.talkWhole }.joinToString("|", "\\b(", ")\\b", transform = Regex::escape))

    /** Of all languages, as [EndWords.normalise] leaves them. */
    private fun words(group: (QuickWordList) -> List<String>): List<String> =
        SpokenLanguage.all.flatMap { group(it.quickWords) }.map(EndWords::normalise).distinct()

    /** The longest words a request of this kind runs to, normalised. */
    private const val MAX_LEN = 24

    /** A short request rather than talk: what Muse may run as a quick action when the device cannot read it. */
    fun mayBeRequest(raw: String): Boolean {
        val lower = raw.lowercase()
        if (talkWords.any { lower.contains(it) } || talkWhole.containsMatchIn(lower.replace("'", ""))) return false
        val t = SpokenWords.asked(raw)
        return t.isNotEmpty() && t.length <= 30
    }

    /**
     * The quick action [raw] asks for, or null. [widgets]: saved widgets, newest last, with what
     * the owner calls them; [topicWords]: topic words (天気) and the name parts they stand for.
     */
    fun parse(raw: String, widgets: List<QuickActions.WidgetRef>, topicWords: Map<String, List<String>>): Intent? {
        val lower = raw.lowercase()
        if (talkWords.any { lower.contains(it) } || talkWhole.containsMatchIn(lower.replace("'", ""))) return null
        var t = SpokenWords.asked(raw)
        if (t.isEmpty() || t.length > MAX_LEN) return null

        // Every token the words may hold, longest first so 次の曲 wins over 次 and 天気予報 over 天気.
        val tokens = HashMap<String, String>()
        acts.keys.forEach { tokens[it] = "act:$it" }
        musicWords.forEach { tokens[it] = MUSIC }
        listWords.forEach { tokens[it] = LIST }
        directions.forEach { (word, dir) -> tokens[word] = dir }
        volumeWords.forEach { tokens[it] = VOLUME }
        lightWords.forEach { tokens[it] = LIGHT }
        widgetWords.forEach { tokens[it] = WIDGET }
        playerWords.forEach { tokens[it] = PLAYER }
        widgets.forEach { w ->
            w.words.forEach { tokens[EndWords.normalise(it)] = "w:${w.name}" }
            tokens[w.name.replace("-", "").replace("_", "")] = "w:${w.name}"
        }
        topicWords.forEach { (word, keys) ->
            val name = widgets.lastOrNull { w -> keys.any { w.name.contains(it) } }?.name
            tokens.putIfAbsent(word, if (name != null) "w:$name" else "topic")
        }
        val found = ArrayList<String>()
        // Of two as long, the one said first: 一つ前 before 前の曲 in 一つ前の曲.
        val said = t
        for (tok in tokens.keys.sortedWith(compareByDescending<String> { it.length }.thenBy { said.indexOf(it) })) {
            if (tok.isEmpty()) continue
            while (t.contains(tok)) {
                found += tokens.getValue(tok).let { if (it.startsWith("act:")) "act:" + acts.getValue(tok).name else it }
                t = t.replaceFirst(tok, " ")
            }
        }
        // What is left must be fillers only.
        var rest = t.replace(" ", "")
        for (f in fillers.sortedByDescending { it.length }) rest = rest.replace(f, "")
        if (rest.isNotEmpty()) return null

        val small = smallWords.any { lower.contains(it) }
        val dirs = found.filter { it == UP || it == DOWN }.distinct()
        if (dirs.size > 1) return null
        var actsFound = found.filter { it.startsWith("act:") }.map { Act.valueOf(it.removePrefix("act:")) }.distinct()
        // Up or down: the screen when it is named, else the volume (音量, or the music: 音楽を小さく).
        dirs.singleOrNull()?.let { dir ->
            val screen = LIGHT in found
            if (!screen && VOLUME !in found && MUSIC !in found) return null
            if (actsFound.isNotEmpty()) return null
            actsFound = listOf(when {
                screen && dir == UP -> Act.BRIGHTER
                screen -> Act.DARKER
                dir == UP -> Act.VOLUME_UP
                else -> Act.VOLUME_DOWN
            })
        }
        if (actsFound.size != 1) return null
        val act = actsFound.single()
        // The playlist: only shown ("プレイリストを開いて"), with nothing else named.
        if (LIST in found) {
            return if (act == Act.SHOW && found.none { it.startsWith("w:") } && WIDGET !in found && VOLUME !in found && LIGHT !in found)
                Intent(Act.QUEUE) else null
        }
        if (act == Act.VOLUME_UP || act == Act.VOLUME_DOWN || act == Act.BRIGHTER || act == Act.DARKER) {
            return if (found.any { it.startsWith("w:") } || WIDGET in found) null else Intent(act, small = small)
        }
        if (VOLUME in found || LIGHT in found) return null
        val named = found.filter { it.startsWith("w:") }.map { it.removePrefix("w:") }.distinct()
        if ("topic" in found) return null // a topic no saved widget is about
        val music = MUSIC in found
        val widget = WIDGET in found
        val player = PLAYER in found || (music && widget)
        return when (act) {
            Act.SHOW -> when {
                player -> if (named.isEmpty()) Intent(Act.SHOW, WidgetControls.PLAYER) else null
                music -> null
                named.size == 1 -> Intent(Act.SHOW, named.single())
                named.isEmpty() && widget -> Intent(Act.SHOW, null)
                else -> null
            }
            Act.HIDE -> if ((music && !player) || named.size > 1) null else Intent(Act.HIDE)
            // 次 alone or 次の曲 are music; 次 with a widget's name is not.
            else -> if (named.isNotEmpty() || widget) null else Intent(act)
        }
    }
}
