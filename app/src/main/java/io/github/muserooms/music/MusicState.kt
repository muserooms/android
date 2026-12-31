package io.github.muserooms.music

/** One entry of a play queue: from the media session's queue, or from the now-playing folder of the browse tree. */
data class QueueEntry(
    val title: String,
    val artist: String? = null,
    /** The session's queue id, when the entry came from the session's queue. */
    val queueId: Long? = null,
    /** The browse tree's media id, when the entry came from the now-playing folder. */
    val mediaId: String? = null,
)

/** What plays, as the player was last read. Times are elapsedRealtime ms. */
data class MusicState(
    /** MuseRooms is bound to the Bluetooth media browser service and holds its session. */
    val session: Boolean = false,
    /** A phone is connected to the Echo Show as an audio source (A2DP sink). */
    val phoneConnected: Boolean = false,
    val device: String? = null,
    /** playing, paused, stopped, buffering, error or unknown, as media.now_playing reports it. */
    val playback: String = "unknown",
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    /** The position at [positionAt], moving at [speed] while playing. */
    val positionMs: Long? = null,
    val positionAt: Long = 0L,
    val speed: Float = 1f,
    val hasArt: Boolean = false,
    val queue: List<QueueEntry> = emptyList(),
    val queueTitle: String? = null,
    /** The session's active queue item, when the phone reports one. */
    val activeQueueId: Long? = null,
    /** When playback was last seen playing; the now-playing card stays a while after a pause. */
    val playingSeenAt: Long? = null,
) {
    /** A phone is connected and its session can be controlled. */
    val active: Boolean get() = session && phoneConnected
    /** It plays now. */
    val playing: Boolean get() = active && playback == "playing"
}
