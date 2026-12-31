package io.github.muserooms.ask

/**
 * Whether words can be the answer to the question on the screen. They arrive as text a moment after they were said,
 * so a "うん" from before the question can come when it already shows. Words that arrive sooner than anyone could have
 * read it, answered and been written down do not count; the owner can say it again or press.
 */
internal class AnswerTiming(private val clock: () -> Long) {
    @Volatile private var askedAt = 0L

    /** A question comes up now. */
    fun asked() { askedAt = clock() }

    /** For words that arrive now. */
    fun counts(): Boolean = clock() - askedAt >= READ_AND_SAID_MS

    private companion object { const val READ_AND_SAID_MS = 2_000L }
}
