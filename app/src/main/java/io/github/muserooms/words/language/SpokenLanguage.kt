package io.github.muserooms.words.language

/** The words of one language that the app listens for. A further language is one more of these in [all]. */
internal interface SpokenLanguage {
    val endWords: EndWordList
    val quickWords: QuickWordList
    /** Words for what a widget is about, and parts of a widget name they stand for. */
    val topics: Map<String, List<String>>
    /** What the main chat is called. */
    val mainChat: List<String>
    /**
     * Regular expressions for the wish to go on in another chat, on words without spaces and marks. [name]: one for the chat's
     * name; [chatWord]: goes after the word for a chat, "?" when that may be left out.
     */
    fun chatRequests(name: String, chatWord: String): List<String>

    companion object {
        /** All of them are listened for, whatever language the screen is in: "bye" is said in many. */
        val all: List<SpokenLanguage> = listOf(Japanese, English, Chinese)
    }
}

/** How a conversation is ended in one language; see `EndWords` for what each group may do. Written as said, without marks and spaces mattering. */
internal class EndWordList(
    /** They end the conversation at any point. */
    val goodbyes: List<String>,
    /** In a phone call these may mean that call as well as the talk with Muse. */
    val endings: List<String>,
    /** They end it only as the first thing said. */
    val firstOnly: List<String>,
    /** What people say before a goodbye. */
    val leads: List<String>,
    /** Polite or soft endings of a word. */
    val tails: List<String> = emptyList(),
)
