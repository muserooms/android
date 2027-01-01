package io.github.muserooms.ui.call

import io.github.muserooms.state.partPictures

/** The words of the last conversation for the talk card, in memory only. They go with the owner who had it. */
internal class LastTalk {
    var words = ""
        private set
    private var owner = ""
    private var seen = ""

    /** [shown]: the words of the conversation as they are now; none between two conversations. */
    fun follow(ownerKey: String, shown: String) {
        if (ownerKey != owner) words = ""
        else if (shown.isNotBlank() && shown != seen) words = wordsOnly(shown)
        owner = ownerKey
        seen = shown
    }

    /** The pictures go with the conversation. */
    private fun wordsOnly(shown: String) = shown.split("\n\n").map { partPictures(it).first }.filter { it.isNotBlank() }.joinToString("\n\n")
}
