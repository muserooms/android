package io.github.muserooms.state

import io.github.muserooms.muse.protocol.HttpStatusException

/** Why the last conversation did not open, or broke off: the screen says it, with what the owner can do. */
data class CallFailure(
    val why: Why,
    /** The side chat that is gone, for [Why.CHAT_GONE]. */
    val chat: String = "",
    /** What the server answered, for [Why.SERVER]. */
    val status: Int = 0,
) {
    enum class Why { CHAT_GONE, SERVER, UNREACHABLE, BROKEN_OFF }

    companion object {
        /** [opened]: Muse had answered already. [error]: what ended it, if anything was thrown. */
        internal fun of(opened: Boolean, error: Exception?): CallFailure = when {
            opened -> CallFailure(Why.BROKEN_OFF)
            error is HttpStatusException -> CallFailure(Why.SERVER, status = error.status)
            else -> CallFailure(Why.UNREACHABLE)
        }
    }
}
