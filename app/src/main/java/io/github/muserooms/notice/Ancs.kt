package io.github.muserooms.notice

/**
 * Apple Notification Center Service: what an iPhone tells a paired accessory about its notifications.
 * MuseRooms shows ringing calls and, if the owner allows, other notifications. Pure parsing;
 * [AncsLink] keeps the connection.
 */
internal object Ancs {
    const val EVENT_ADDED = 0
    const val EVENT_REMOVED = 2
    const val FLAG_SILENT = 0x01
    const val FLAG_PRE_EXISTING = 0x04
    const val CATEGORY_INCOMING_CALL = 1
    const val CATEGORY_MISSED_CALL = 2
    /** Active call: an answered one, or one made from the phone. The Phone app sends it until the call ends. */
    const val CATEGORY_ACTIVE_CALL = 12
    const val PHONE_APP = "com.apple.mobilephone"
    private const val CMD_NOTIFICATION = 0
    private const val CMD_APP = 1
    private const val ATTR_APP = 0
    private const val ATTR_TITLE = 1
    private const val ATTR_SUBTITLE = 2
    private const val ATTR_MESSAGE = 3
    private const val ATTR_DATE = 5
    private const val APP_NAME = 0
    const val TITLE_MAX = 64
    const val SUBTITLE_MAX = 64
    /** As much of the message as the phone will send, for Muse to read later. */
    const val MESSAGE_MAX = 500

    data class Event(val id: Int, val flags: Int, val category: Int, val uid: Int)

    fun event(v: ByteArray): Event? {
        if (v.size < 8) return null
        return Event(v[0].toInt() and 0xff, v[1].toInt() and 0xff, v[2].toInt() and 0xff, uid(v, 4))
    }

    private fun uid(v: ByteArray, at: Int) = (v[at].toInt() and 0xff) or ((v[at + 1].toInt() and 0xff) shl 8) or
        ((v[at + 2].toInt() and 0xff) shl 16) or ((v[at + 3].toInt() and 0xff) shl 24)

    private val KINDS = listOf(NoticeKind.OTHER, NoticeKind.INCOMING_CALL, NoticeKind.MISSED_CALL, NoticeKind.VOICEMAIL, NoticeKind.SOCIAL,
        NoticeKind.SCHEDULE, NoticeKind.EMAIL, NoticeKind.NEWS, NoticeKind.HEALTH_AND_FITNESS, NoticeKind.BUSINESS_AND_FINANCE,
        NoticeKind.LOCATION, NoticeKind.ENTERTAINMENT, NoticeKind.ACTIVE_CALL)

    /** Apple's [category], by its number. */
    fun kind(category: Int): NoticeKind = KINDS.getOrElse(category) { NoticeKind.OTHER }

    /** Whether an added notification may be a call, worth asking about. */
    fun mayBeCall(category: Int) = category == CATEGORY_INCOMING_CALL || category == CATEGORY_ACTIVE_CALL

    /** Whether a notification of [category] is a call that rings, from the Phone app or another. */
    fun isRinging(category: Int) = category == CATEGORY_INCOMING_CALL

    /** Whether a notification of [category] from [app] is a call going on. */
    fun isTalking(category: Int, app: String) = category == CATEGORY_ACTIVE_CALL && app == PHONE_APP

    /** One like [isNews], but from before the link came up. */
    fun isEarlierNews(e: Event) = e.flags and FLAG_PRE_EXISTING != 0 && isNews(e.copy(flags = e.flags and FLAG_PRE_EXISTING.inv()))

    /** A new notification to show: not a call, not one the phone had already, not a silent one. */
    fun isNews(e: Event) = !mayBeCall(e.category) && e.category != CATEGORY_MISSED_CALL &&
        e.flags and (FLAG_PRE_EXISTING or FLAG_SILENT) == 0

    /**
     * GetNotificationAttributes for [uid]: everything the phone tells about it. The app, the title (the
     * caller, the sender), the subtitle, the message and the phone's own time for it.
     */
    fun askAttributes(uid: Int): ByteArray = byteArrayOf(
        CMD_NOTIFICATION.toByte(), uid.toByte(), (uid shr 8).toByte(), (uid shr 16).toByte(), (uid shr 24).toByte(),
        ATTR_APP.toByte(),
        ATTR_TITLE.toByte(), TITLE_MAX.toByte(), 0,
        ATTR_SUBTITLE.toByte(), SUBTITLE_MAX.toByte(), 0,
        ATTR_MESSAGE.toByte(), (MESSAGE_MAX and 0xff).toByte(), (MESSAGE_MAX shr 8).toByte(),
        ATTR_DATE.toByte(),
    )

    /** The first line of a message, without the spaces around it. */
    fun firstLine(message: String): String = message.trim().lineSequence().firstOrNull()?.trim().orEmpty()

    /** GetAppAttributes for [app]: its display name. */
    fun askAppName(app: String): ByteArray =
        byteArrayOf(CMD_APP.toByte()) + app.toByteArray(Charsets.UTF_8) + byteArrayOf(0, APP_NAME.toByte())

    sealed interface Reply
    data class Attributes(
        val uid: Int, val app: String, val title: String, val message: String,
        val subtitle: String = "",
        /** The phone's time for it, as it sends it: yyyyMMdd'T'HHmmSS in the phone's own zone. */
        val date: String = "",
    ) : Reply
    data class AppName(val app: String, val name: String) : Reply

    /**
     * Gathers an answer on the data source, which arrives split over several notifications when it
     * is longer than the link's packets. Returns it once every attribute asked for is in.
     */
    class Answer {
        private var buf = ByteArray(0)
        private var lastAt = 0L

        fun reset() { buf = ByteArray(0) }

        /**
         * [part] of an answer, arriving at [now] (ms). A part long after the last one starts a new
         * answer: the rest of an earlier one was lost, and it must not run into this one.
         */
        fun add(part: ByteArray, now: Long = 0L): Reply? {
            if (buf.isNotEmpty() && now - lastAt > PART_GAP_MS) reset()
            lastAt = now
            buf += part
            val reply = when (buf.firstOrNull()?.toInt()) {
                null -> return null
                CMD_NOTIFICATION -> notification()
                CMD_APP -> app()
                else -> { reset(); return null }
            }
            if (reply != null) reset()
            return reply
        }

        private fun notification(): Attributes? {
            if (buf.size < 5) return null
            val values = attributes(5, 5) ?: return null
            return Attributes(uid(buf, 1), values[ATTR_APP].orEmpty(), values[ATTR_TITLE].orEmpty(), values[ATTR_MESSAGE].orEmpty(),
                values[ATTR_SUBTITLE].orEmpty(), values[ATTR_DATE].orEmpty())
        }

        private fun app(): AppName? {
            val nul = (1 until buf.size).firstOrNull { buf[it].toInt() == 0 } ?: return null
            val values = attributes(nul + 1, 1) ?: return null
            return AppName(String(buf, 1, nul - 1, Charsets.UTF_8), values[APP_NAME].orEmpty())
        }

        /** [count] attributes from [from] on: id, two-byte length, value. Null until all are in. */
        private fun attributes(from: Int, count: Int): Map<Int, String>? {
            val values = HashMap<Int, String>()
            var i = from
            repeat(count) {
                if (i + 3 > buf.size) return null
                val id = buf[i].toInt() and 0xff
                val len = (buf[i + 1].toInt() and 0xff) or ((buf[i + 2].toInt() and 0xff) shl 8)
                if (i + 3 + len > buf.size) return null
                values[id] = String(buf, i + 3, len, Charsets.UTF_8)
                i += 3 + len
            }
            return values
        }

        private companion object {
            /** The parts of one answer come within milliseconds of each other. */
            const val PART_GAP_MS = 1_000L
        }
    }
}

/** A notification or call on the set iPhone, as the phone described it. */
internal data class PhoneNotice(
    val uid: Int, val app: String, val appName: String, val title: String,
    /** The first line, for the screen. */
    val message: String,
    /** The whole message as the phone gave it (up to [Ancs.MESSAGE_MAX] bytes), for Muse. */
    val body: String = "",
    val subtitle: String = "",
    /** The phone's time for it, as it sends it (yyyyMMdd'T'HHmmSS). */
    val date: String = "",
    /** Apple's category: 4 social, 5 schedule, 6 email, 7 news … ; 1 an incoming call. */
    val category: Int = 0,
)
