package io.github.muserooms.talk.quick

import io.github.muserooms.widget.WidgetControls
import io.github.muserooms.words.EndWords
import io.github.muserooms.words.SpokenWords
import io.github.muserooms.words.language.QuickWordList
import io.github.muserooms.words.language.SpokenLanguage

/** A saved widget as the phrases see it: its name and what the owner calls it. */
internal data class WidgetRef(val name: String, val words: List<String> = emptyList())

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

    /** What one word of a request stands for. */
    private sealed interface Word
    private enum class Thing : Word { MUSIC, PLAYLIST, VOLUME, LIGHT, WIDGET, PLAYER }
    private enum class Direction : Word { UP, DOWN }
    private data class Do(val act: Act) : Word
    private data class Named(val widget: String) : Word

    /** What every word means that is known without the saved widgets. Of a word with two meanings the later one holds. */
    private val known: Map<String, Word> = buildMap {
        fun name(word: Word, group: (QuickWordList) -> List<String>) = words(group).forEach { put(it, word) }
        name(Do(Act.NEXT)) { it.next }
        name(Do(Act.PREVIOUS)) { it.previous }
        name(Do(Act.RESTART)) { it.restart }
        name(Do(Act.PLAY)) { it.play }
        name(Do(Act.PAUSE)) { it.pause }
        name(Do(Act.SHOW)) { it.show }
        name(Do(Act.HIDE)) { it.hide }
        name(Do(Act.VOLUME_DOWN)) { it.quieter }
        name(Do(Act.BRIGHTER)) { it.brighter }
        name(Do(Act.DARKER)) { it.darker }
        name(Thing.MUSIC) { it.music }
        name(Thing.PLAYLIST) { it.playlist }
        name(Direction.UP) { it.up }
        name(Direction.DOWN) { it.down }
        name(Thing.VOLUME) { it.volume }
        name(Thing.LIGHT) { it.light }
        name(Thing.WIDGET) { it.widget }
        // 音楽のウィジェット means it too.
        name(Thing.PLAYER) { it.player }
    }
    private val fillers = words { it.fillers }.sortedByDescending { it.length }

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
        if (isTalk(raw.lowercase())) return false
        val t = SpokenWords.asked(raw)
        return t.isNotEmpty() && t.length <= 30
    }

    /**
     * The quick action [raw] asks for, or null. [widgets]: saved widgets, newest last, with what
     * the owner calls them.
     */
    fun parse(raw: String, widgets: List<WidgetRef>): Intent? {
        val lower = raw.lowercase()
        if (isTalk(lower)) return null
        val asked = SpokenWords.asked(raw)
        if (asked.isEmpty() || asked.length > MAX_LEN) return null
        return meaning(wordsOf(asked, known + names(widgets)) ?: return null, small = smallWords.any { it in lower })
    }

    /** A question or talk about something, however short. */
    private fun isTalk(lower: String) = talkWords.any { it in lower } || talkWhole.containsMatchIn(lower.replace("'", ""))

    private fun names(widgets: List<WidgetRef>): Map<String, Word> = buildMap {
        widgets.forEach { w ->
            w.words.forEach { put(EndWords.normalise(it), Named(w.name)) }
            put(w.name.replace("-", "").replace("_", ""), Named(w.name))
        }
    }

    /** What the words of [asked] stand for, or null when something else is said too. */
    private fun wordsOf(asked: String, meanings: Map<String, Word>): Set<Word>? {
        val found = LinkedHashSet<Word>()
        var rest = asked
        // Longest first, so 次の曲 wins over 次 and 天気予報 over 天気; of two as long, the one said first: 一つ前 before 前の曲 in 一つ前の曲.
        for (word in meanings.keys.filter { it.isNotEmpty() && it in asked }.sortedWith(compareByDescending<String> { it.length }.thenBy { asked.indexOf(it) })) {
            if (word !in rest) continue
            found += meanings.getValue(word)
            rest = rest.replace(word, " ")
        }
        rest = rest.replace(" ", "")
        for (filler in fillers) rest = rest.replace(filler, "")
        return found.takeIf { rest.isEmpty() }
    }

    private fun meaning(words: Set<Word>, small: Boolean): Intent? {
        val asked = words.filterIsInstance<Do>().map { it.act }
        val directions = words.filterIsInstance<Direction>()
        val act = when (directions.size) {
            0 -> asked.singleOrNull()
            1 -> if (asked.isEmpty()) turned(directions.single(), words) else null
            else -> null
        } ?: return null
        val named = words.filterIsInstance<Named>().map { it.widget }
        val widget = Thing.WIDGET in words
        return when {
            // The playlist: only shown ("プレイリストを開いて"), with nothing else named.
            Thing.PLAYLIST in words -> if (act == Act.SHOW && named.isEmpty() && !widget && Thing.VOLUME !in words && Thing.LIGHT !in words) Intent(Act.QUEUE) else null
            act in LEVELS -> if (named.isNotEmpty() || widget) null else Intent(act, small = small)
            Thing.VOLUME in words || Thing.LIGHT in words -> null
            act == Act.SHOW || act == Act.HIDE -> onScreen(act, named, widget, Thing.MUSIC in words, Thing.PLAYER in words)
            // 次 alone or 次の曲 are music; 次 with a widget's name is not.
            else -> if (named.isNotEmpty() || widget) null else Intent(act)
        }
    }

    /** Up or down: the screen when it is named, else the volume (音量, or the music: 音楽を小さく). */
    private fun turned(direction: Direction, words: Set<Word>): Act? {
        val up = direction == Direction.UP
        return when {
            Thing.LIGHT in words -> if (up) Act.BRIGHTER else Act.DARKER
            Thing.VOLUME in words || Thing.MUSIC in words -> if (up) Act.VOLUME_UP else Act.VOLUME_DOWN
            else -> null
        }
    }

    /** A widget or the music player, to show or to put away. */
    private fun onScreen(act: Act, named: List<String>, widget: Boolean, music: Boolean, playerNamed: Boolean): Intent? {
        val player = playerNamed || music && widget
        return when {
            act == Act.HIDE -> if (music && !player || named.size > 1) null else Intent(Act.HIDE)
            player -> if (named.isEmpty()) Intent(Act.SHOW, WidgetControls.PLAYER) else null
            music -> null
            named.size == 1 -> Intent(Act.SHOW, named.single())
            named.isEmpty() && widget -> Intent(Act.SHOW, null)
            else -> null
        }
    }

    private val LEVELS = setOf(Act.VOLUME_UP, Act.VOLUME_DOWN, Act.BRIGHTER, Act.DARKER)
}
