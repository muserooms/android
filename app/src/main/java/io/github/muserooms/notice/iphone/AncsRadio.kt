package io.github.muserooms.notice.iphone

/**
 * Which of the phone's two radios to ask for its notices, and how long to wait for it. They are also there over the link
 * that carries its sound (BR/EDR), which is up by the time the phone counts as connected: that comes first, unless LE is
 * up, and LE for a phone that does not offer them there. An iPhone answers on LE only now and then, mostly while it is used.
 */
internal class AncsRadio(
    private val leUp: () -> Boolean,
) {
    /** Whether to ask over LE this time, instead of over the link of its sound. */
    var overLe = false
        private set
    private var retryMs = FIRST_RETRY_MS

    /** Whether the phone has an LE link now. */
    val leIsUp: Boolean get() = leUp()

    /** Whether [overLe] is what the phone uses now. */
    val fits: Boolean get() = overLe == leIsUp

    /** To wait for the phone to show itself: LE, without a link there yet. */
    val whenSeen: Boolean get() = overLe && !leIsUp

    /** How long a connection may take on this radio. */
    val answerMs: Long get() = if (overLe) LE_WAIT_MS else CLASSIC_WAIT_MS

    /** About to connect: LE when it is up, whatever was planned. */
    fun choose() { if (leIsUp) overLe = true }

    fun planClassic() { overLe = false }
    fun planLe() { overLe = true }
    fun planOther() { overLe = !overLe }

    /** The notices come, or it is a new start: the next break is retried soon. */
    fun retrySoon() { retryMs = FIRST_RETRY_MS }

    /** How long to wait before the next try; twice as long each time. */
    fun nextRetryMs(): Long {
        val ms = retryMs
        retryMs = (retryMs * 2).coerceAtMost(MAX_RETRY_MS)
        return ms
    }

    private companion object {
        const val LE_WAIT_MS = 300_000L
        const val CLASSIC_WAIT_MS = 30_000L
        const val FIRST_RETRY_MS = 10_000L
        const val MAX_RETRY_MS = 300_000L
    }
}
