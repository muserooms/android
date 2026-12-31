package io.github.muserooms.state

enum class ErrorSeverity {
    NONE,
    NETWORK_WARNING,
    AUTH_REQUIRED,
}

/** What is wrong now, and the words for it. Whoever ends it goes by its [kind], never by its words. */
data class Problem(val kind: Kind, val message: String) {
    enum class Kind(val severity: ErrorSeverity) {
        NO_WIFI(ErrorSeverity.NETWORK_WARNING),
        /** The end of a conversation is not confirmed yet, and the wake word is paused for as long. */
        END_PENDING(ErrorSeverity.NETWORK_WARNING),
        /** The connection, a conversation or the microphone. */
        OTHER(ErrorSeverity.NETWORK_WARNING),
        PAIR_AGAIN(ErrorSeverity.AUTH_REQUIRED),
        /** Kept, but not shown as a warning. */
        NOTE(ErrorSeverity.NONE),
    }
}
