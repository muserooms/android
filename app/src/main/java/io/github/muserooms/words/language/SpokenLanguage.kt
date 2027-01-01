package io.github.muserooms.words.language

/** The words of one language that the app listens for. A further language is one more of these in [all]. */
internal interface SpokenLanguage {
    /** What is said before Muse's name to call it, and that name as it may be written; without marks and long vowels. */
    val heys: List<String> get() = emptyList()
    val museNames: List<String> get() = emptyList()
    val endWords: EndWordList
    val quickWords: QuickWordList
    val phoneCallWords: PhoneCallWords
    val pictureWords: PictureWordList
    /** How a question, or the wish for an answer, ends without a question mark. */
    val questionEndings: List<String>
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

/** The wish to end a phone call in one language, as regular expressions on words without spaces and marks, with hiragana for katakana. */
internal class PhoneCallWords(
    /** The words name the call: 電話切って. */
    named: String,
    /** They do not, and may mean the talk with Muse as well: 切って. */
    short: String,
) {
    val named = Regex(named)
    val short = Regex(short)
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
    /** Those of [goodbyes] that ask something when said as a question: "That's all?" */
    val askable: List<String> = emptyList(),
)

/** How a picture of the conversation is brought to the whole screen in one language; see `PictureWords`. Written as said. */
internal class PictureWordList(
    val open: List<String>,
    // While one has the whole screen.
    val next: List<String>,
    val previous: List<String>,
    val close: List<String>,
    /** A picture or a video, with what ties it to the rest: 次の画像, 画像を大きくして. */
    val things: List<String>,
    val tails: List<String>,
    /** The whole screen by its name: a request with it is about a picture, unless it has one of [others] in it. */
    val full: List<String>,
    /** With [full]: away from it. */
    val leave: List<String>,
    /** Somewhere in a short request while one has the screen: away with it. */
    val shut: List<String>,
    /** What else can be large, be closed or be asked for. */
    val others: List<String>,
)
