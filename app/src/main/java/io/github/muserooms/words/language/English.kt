package io.github.muserooms.words.language

internal object English : SpokenLanguage {
    override val endWords = EndWordList(
        goodbyes = listOf("bye", "bye bye", "goodbye", "that's all"),
        endings = listOf("end call", "hang up"),
        firstOnly = listOf("stop", "cancel", "never mind", "nothing"),
        leads = listOf("OK", "okay", "alright", "well", "yes", "no", "thanks", "thank you", "good night", "Muse", "Hey Muse"),
    )
}
