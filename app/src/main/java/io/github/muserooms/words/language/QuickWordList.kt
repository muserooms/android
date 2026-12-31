package io.github.muserooms.words.language

/** What a short request is made of in one language; `QuickIntent` puts them together. Written as said, without marks and spaces mattering. */
internal class QuickWordList(
    // What to do.
    val next: List<String>,
    val previous: List<String>,
    val restart: List<String>,
    val play: List<String>,
    val pause: List<String>,
    val show: List<String>,
    val hide: List<String>,
    val quieter: List<String>,
    val brighter: List<String>,
    val darker: List<String>,
    /** Up and down, which need a volume, the music or the screen to mean anything. */
    val up: List<String>,
    val down: List<String>,
    // What with.
    val music: List<String>,
    val playlist: List<String>,
    val volume: List<String>,
    val light: List<String>,
    val widget: List<String>,
    /** The built-in music player. */
    val player: List<String>,
    /** Only a little. */
    val little: List<String>,
    /** Words that carry nothing here: particles, politeness, softeners, articles. */
    val fillers: List<String>,
    /** Signs of a question or a request to talk: never a quick action. */
    val talk: List<String>,
    /** The same, but only as a whole word ("show" holds "how"). */
    val talkWhole: List<String> = emptyList(),
    /** Polite or soft endings of a phrase the owner registered. */
    val tails: List<String> = emptyList(),
)
