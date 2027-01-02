package io.github.muserooms.ask

/** The words of the owner's yes and no in English; [OwnerAnswers] weighs them. */
internal object EnglishAnswers {
    // Whether to make a phone call: whole answers.
    val callYes = listOf("ok", "okay", "yes", "yes please", "sure", "call them", "go ahead")
    val callNo = listOf("no", "no thanks", "cancel", "don't", "stop")

    // What Muse may read or do.
    val always = listOf("always")
    val once = listOf("okay", "ok", "yes", "yeah", "sure", "allow")
    /** For Muse's call, too. */
    val deny = listOf("deny", "don't")
    /** What may stand around an answer without making it something else. */
    val around = listOf("hey muse", "once", "it", "please", "this time", "from now on")
    /** What may stand around a no, besides those. */
    val aroundNo = listOf("no", "thanks", "thank you", "allow", "read", "that")

    // Whether to talk with Muse, who calls. Words are read whole, in the text with its spaces: "yesterday" and "Tokyo" say nothing.
    val yes = Regex("^(?:(?:あ+|お+|うん|はい|oh|well|hey|muse|of course)[\\s、。，,.!！?？]*)*(?:okay|ok|yeah|sure|yes)(?![a-z])")
    val no = Regex("\\b(?:no|nope|nah|not now|not today|later|wait|busy|can't|cannot|don't|stop|cancel|never mind)\\b")
    val cannotTell = Regex("\\b(?:not sure|don't know|no problem|no worries|why not|can't hear)\\b")
    /** What may come before a yes in Japanese. */
    val beforeYes = listOf("hey muse", "muse", "oh", "well", "of course")
    /** Words that turn a yes word around. */
    val eitherWay = listOf("but", "not")
}
