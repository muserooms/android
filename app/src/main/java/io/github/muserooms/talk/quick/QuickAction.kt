package io.github.muserooms.talk.quick

import io.github.muserooms.words.SpokenWords
import io.github.muserooms.words.language.SpokenLanguage
import org.json.JSONObject

/** A [phrase] the owner registered through Muse, and what it runs. */
internal data class QuickAction(val phrase: String, val steps: List<Step>) {
    /** One step: a device command and its parameters. */
    data class Step(val command: String, val params: JSONObject = JSONObject())

    /** Whether [said] is this phrase. */
    fun isFor(said: String): Boolean = key(phrase) == key(said)

    companion object {
        private val tails = SpokenLanguage.all.flatMap { it.quickWords.tails }

        /** The phrase as compared: letters and digits only, no polite tail. */
        fun key(text: String): String {
            var t = SpokenWords.asked(text)
            for (tail in tails) if (t.length > tail.length && t.endsWith(tail)) { t = t.removeSuffix(tail); break }
            return t
        }
    }
}
