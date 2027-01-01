package io.github.muserooms.notice

/** Where a notice comes from. Each source turns what it receives into a [Notice]; what follows is the same for all. */
internal data class NoticeSource(val name: String) {
    companion object {
        /** The set iPhone, over Bluetooth (`notice/iphone/`). */
        val IPHONE = NoticeSource("iphone")
    }
}

/** One notice of a source, by the [key] the source knows it by: two sources may use the same one. */
internal data class NoticeId(val source: NoticeSource, val key: String)

/** An app that sends notices, by the [id] its source gives it. */
internal data class NoticeApp(val source: NoticeSource, val id: String) {
    /** As the settings and the icons keep it. An iPhone's app is its bundle id alone, as it was before there were sources. */
    val key: String get() = if (source == NoticeSource.IPHONE) id else "${source.name}/$id"

    companion object {
        /** The iPhone's own Phone app, by its bundle id. */
        const val IPHONE_PHONE = "com.apple.mobilephone"

        /** The app of a [key]. An iPhone's bundle id has no slash. */
        fun of(key: String): NoticeApp =
            if ('/' in key) NoticeApp(NoticeSource(key.substringBefore('/')), key.substringAfter('/')) else NoticeApp(NoticeSource.IPHONE, key)
    }
}

/** What a notice is about. The [word] is what Muse reads and the log keeps. */
internal enum class NoticeKind {
    OTHER, INCOMING_CALL, MISSED_CALL, VOICEMAIL, SOCIAL, SCHEDULE, EMAIL, NEWS, HEALTH_AND_FITNESS, BUSINESS_AND_FINANCE, LOCATION,
    ENTERTAINMENT, ACTIVE_CALL;

    val word: String get() = name.lowercase()
    val isCall: Boolean get() = this == INCOMING_CALL || this == ACTIVE_CALL || this == MISSED_CALL

    companion object {
        fun of(word: String): NoticeKind? = entries.find { it.word == word }

        /** Apple's category, by its [number]: an iPhone tells it, and the log of an older version has it. */
        fun ofApple(number: Int): NoticeKind = APPLE.getOrElse(number) { OTHER }

        private val APPLE = listOf(OTHER, INCOMING_CALL, MISSED_CALL, VOICEMAIL, SOCIAL, SCHEDULE, EMAIL, NEWS, HEALTH_AND_FITNESS,
            BUSINESS_AND_FINANCE, LOCATION, ENTERTAINMENT, ACTIVE_CALL)
    }
}

/** A notification from any source, as the screen, the log and the settings need it. */
internal data class Notice(
    val id: NoticeId, val app: NoticeApp, val appName: String, val title: String,
    /** The first line, for the screen. */
    val message: String,
    /** The whole message, for Muse. */
    val body: String = "",
    val subtitle: String = "",
    /** The source's own time for it, as it gave it. */
    val time: String = "",
    val kind: NoticeKind = NoticeKind.OTHER,
    /** From the Muse app: an open conversation may show the same message. */
    val fromMuse: Boolean = false,
)
