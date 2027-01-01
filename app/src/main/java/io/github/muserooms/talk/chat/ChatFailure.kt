package io.github.muserooms.talk.chat

/** What the error of a message the device sent to a chat of its own says about it: the notices and the word of an update go that way. */
internal object ChatFailure {
    /** What the SDK says before a message has left. */
    private const val NO_LINK = "WebSocket not connected"
    private const val LINK_LOST = "WebSocket send failed"
    private val REFUSED = Regex("Chat request refused: HTTP 4\\d\\d")

    /** Whether a send that ended in [e] surely never reached Muse: refused, or no link to send it on. Otherwise it may have, and is not sent twice. */
    fun neverArrived(e: Exception): Boolean = e.message.orEmpty().let {
        it == NO_LINK || it == LINK_LOST || refused(e)
    }

    /** Whether the chat it was sent to may be the reason: the server no longer knows it, or never made it. */
    fun chatInDoubt(e: Exception): Boolean = !neverArrived(e) || refused(e)

    /** Muse's side refused it, for example because it no longer knows the chat. */
    fun refused(e: Exception): Boolean = e.message.orEmpty().let { it == "Chat request rejected" || REFUSED.matches(it) }
}
