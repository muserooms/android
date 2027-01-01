package io.github.muserooms.state

/** A picture or a video that came in a conversation. [source]: a file on Muse's VM, or an https address. */
data class ChatMedia(val id: String, val kind: Kind, val source: String, val title: String = "") {
    enum class Kind { IMAGE, VIDEO }
}
