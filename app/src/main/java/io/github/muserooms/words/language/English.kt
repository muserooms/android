package io.github.muserooms.words.language

internal object English : SpokenLanguage {
    override val heys = listOf("hey")
    override val museNames = listOf("muse")

    override val endWords = EndWordList(
        goodbyes = listOf("bye", "bye bye", "goodbye", "that's all"),
        endings = listOf("end call", "hang up"),
        firstOnly = listOf("stop", "cancel", "never mind", "nothing"),
        askable = listOf("that's all"),
        leads = listOf("OK", "okay", "alright", "well", "yes", "no", "thanks", "thank you", "good night", "Muse", "Hey Muse"),
    )

    override val questionEndings = listOf("let me know", "what do you think", "what about you")

    override val quickWords = QuickWordList(
        next = listOf("next", "skip"),
        previous = listOf("previous", "back", "go back"),
        restart = listOf("restart", "start over", "from the start", "from the beginning"),
        play = listOf("play", "resume", "start"),
        pause = listOf("stop", "pause"),
        show = listOf("show", "open", "display"),
        hide = listOf("close", "hide", "dismiss"),
        quieter = listOf("too loud", "quiet"),
        brighter = listOf("brighter"),
        darker = listOf("darker", "dim"),
        up = listOf("up", "louder", "raise", "increase", "turn up"),
        down = listOf("down", "quieter", "lower", "decrease", "turn down"),
        music = listOf("music", "song", "track", "bgm", "playlist"),
        playlist = listOf("playlist", "queue", "up next"),
        volume = listOf("volume", "sound"),
        light = listOf("brightness", "screen"),
        widget = listOf("widget", "widgets"),
        player = listOf("music player", "player", "now playing"),
        little = listOf("bit", "little", "slightly"),
        fillers = listOf(
            "please", "the", "a", "an", "my", "this", "it", "me", "to", "now", "go", "on", "again", "can", "you",
            "could", "bit", "little", "slightly", "more", "some", "turn",
        ),
        talk = listOf("?"),
        talkWhole = listOf("what", "whats", "which", "who", "when", "why", "how", "tell", "about"),
    )

    private const val CALL = "(the|this|my)?(phonecall|phone|call)"
    private const val ASK = "(please|(can|could|would|will)you(please)?)?"
    override val phoneCallWords = PhoneCallWords(
        named = "$ASK(hangup$CALL|(end|disconnect)$CALL)(please|now|forme)*",
        short = "${ASK}hangup(please|now)*",
    )

    override val pictureWords = PictureWordList(
        open = listOf("full screen", "fullscreen", "make it full screen", "show it full screen", "in full screen", "make it bigger", "enlarge", "enlarge it", "enlarge the", "bigger"),
        next = listOf("next", "next one", "the next", "the next one", "show the next", "show me the next", "show me the next one"),
        previous = listOf("previous", "previous one", "the previous", "go back", "back", "show the previous", "show me the previous", "show me the previous one"),
        close = listOf("close", "close it", "close the", "make it smaller", "exit full screen"),
        things = listOf("picture", "image", "photo", "video"),
        tails = listOf("please", "now"),
        full = listOf("full screen", "fullscreen"),
        leave = listOf("exit", "close", "leave", "stop", "not", "don't"),
        shut = listOf("close", "exit"),
        others = listOf("browser", "web", "page", "widget", "background", "room", "YouTube"),
    )

    override val mainChat = listOf("main")
    override fun chatRequests(name: String, chatWord: String) =
        listOf("$CHAT_GO$name((side)?chat)$chatWord$CHAT_ASK", "$CHAT_GO((side)?chat)$name$CHAT_ASK")

    private const val CHAT_GO = "(please|(can|could|would|will)you(please)?)?(switch|change|go|move|return|takeme)(me|us)?(back|over)?to(the|my)?"
    private const val CHAT_ASK = "(please|now)*"
}
