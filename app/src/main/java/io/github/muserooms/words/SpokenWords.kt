package io.github.muserooms.words

import io.github.muserooms.words.language.SpokenLanguage

/** The owner's words as the features that listen for a request compare them. */
internal object SpokenWords {
    /** The phrase of the owner's own wake word, if there is one. */
    @Volatile var ownWakeWord: () -> String? = { null }

    private val heys = SpokenLanguage.all.flatMap { it.heys }
    private val museNames = SpokenLanguage.all.flatMap { it.museNames }

    /** What [said] asks for: normalised ([EndWords.normalise]), without the wake word in front ("Hey Muse, play music"). */
    fun asked(said: String): String = stripWake(EndWords.normalise(said))

    /** [t] is normalised, so ミューズ reads ミュズ. */
    private fun stripWake(t: String, own: String? = ownWakeWord()): String {
        own?.let(EndWords::normalise)?.takeIf { it.isNotEmpty() && t.startsWith(it) }?.let { return t.removePrefix(it) }
        var s = t
        for (p in heys) if (s.startsWith(p)) { s = s.removePrefix(p); break }
        for (p in museNames) if (s.startsWith(p)) return s.removePrefix(p)
        return t
    }
}
