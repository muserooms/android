package io.github.muserooms.words

/** Whether a text was already said or shown: what Muse writes and what it says of it differ in small things. Pure. */
internal object SameWords {
    /** Most of [text] is in [others], taken together: one message can be spoken in parts, or come shortened. */
    fun covered(text: String, others: List<String>): Boolean {
        val pairs = pairs(text)
        if (pairs.isEmpty()) return others.any { plain(it) == plain(text) }
        val said = others.flatMapTo(HashSet(), ::pairs)
        return pairs.count { it in said } >= pairs.size * ENOUGH
    }

    private fun plain(text: String) = text.lowercase().filter(Char::isLetterOrDigit)
    private fun pairs(text: String) = plain(text).windowed(2)

    private const val ENOUGH = 0.7
}
