package io.github.muserooms.ui.call

/** The words of the last conversation for the talk card, in memory only. They go with the owner who had it. */
internal class LastTalk {
    var words = ""
        private set
    private var owner = ""
    private var seen = ""

    /** [shown]: the words of the conversation as they are now; none between two conversations. */
    fun follow(ownerKey: String, shown: String) {
        if (ownerKey != owner) words = ""
        else if (shown.isNotBlank() && shown != seen) words = shown
        owner = ownerKey
        seen = shown
    }
}
