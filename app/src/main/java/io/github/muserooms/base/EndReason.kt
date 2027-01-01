package io.github.muserooms.base

/** Why a conversation with Muse ended: once per conversation in the log and the dump, and what Muse's server is told. */
internal enum class EndReason {
    USER_HANGUP, BACK_BUTTON, END_WORD, QUICK_ACTION, CHAT_SWITCH, INPUT_OVERFLOW, UI_PREVIEW,
    /** The owner's phone. */
    PHONE_AWAY, PHONE_RINGING, PHONE_CALLING, PHONE_HANG_UP,
    /** Muse called the owner. */
    NO_ANSWER, MUSE_CALL_UNCLEAR, MUSE_CALL_DECLINED, MUSE_CALL_ANSWERED, MUSE_CALL_CANCELLED,
    /** The pairing. */
    OWNER_SWITCHED, REFRESH_REJECTED, REMOTE_UNPAIR, SDK_TOKEN_CHANGED,
    /** The call itself, as the SDK names it. */
    IDLE_TIMEOUT, OVERALL_TIMEOUT, NO_SPEECH, MEDIA_LOST, REMOTE_STOP, REMOTE_END,
    /** It never opened, or broke. */
    TIMEOUT, FAILED,
    /** The app stopped it. */
    CANCELLED;

    val code = name.lowercase()

    companion object {
        /** What the SDK's call returned. One that is new to the app is the other side's end. */
        fun of(code: String): EndReason = entries.firstOrNull { it.code == code } ?: REMOTE_END
    }
}
