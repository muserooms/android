package io.github.muserooms.music

import android.media.session.PlaybackState
import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One entry of a play queue: from the media session's queue, or from the now-playing folder of the browse tree. */
data class QueueEntry(
    val title: String,
    val artist: String? = null,
    /** The session's queue id, when the entry came from the session's queue. */
    val queueId: Long? = null,
    /** The browse tree's media id, when the entry came from the now-playing folder. */
    val mediaId: String? = null,
)

/** What the phone plays over Bluetooth, as [BluetoothMusic] last read it. Times are elapsedRealtime ms. */
data class BluetoothMusicState(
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
}

/** The parts of the Bluetooth music feature that need no Android: wording, JSON and the card's timing. */
object BluetoothMusicModel {
    /** How long the now-playing card stays after playback stops being "playing". */
    const val CARD_LINGER_MS = 2 * 60_000L
    /** How long the card stays at the front when the music starts or the track changes; then the centre. */
    const val CARD_FRONT_MS = 15_000L
    /** The most queue items media.queue returns at once. */
    const val QUEUE_MAX = 50
    const val NO_QUEUE_NOTE = "The phone does not share its play queue over Bluetooth. Only the current track is known."

    fun playbackName(state: Int?): String = when (state) {
        // A phone playing at another speed (2x) can report fast forward: still playing, so the button pauses.
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING -> "playing"
        PlaybackState.STATE_PAUSED -> "paused"
        PlaybackState.STATE_STOPPED -> "stopped"
        PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> "buffering"
        PlaybackState.STATE_ERROR -> "error"
        else -> "unknown"
    }

    /** [next] with [BluetoothMusicState.playingSeenAt] carried over from [prev] and moved to [now] while playing. */
    fun advance(prev: BluetoothMusicState, next: BluetoothMusicState, now: Long): BluetoothMusicState {
        val seen = when {
            !next.active -> null
            next.playback == "playing" || next.playback == "buffering" -> now
            // It played until this moment: while it did, nothing need have been read.
            prev.active && (prev.playback == "playing" || prev.playback == "buffering") -> now
            else -> prev.playingSeenAt
        }
        return next.copy(playingSeenAt = seen)
    }

    /** Whether the now-playing card belongs on the home screen at [now]. */
    /** What names the track, to see it change: title and artist. */
    fun trackKey(s: BluetoothMusicState): String? = s.title?.takeIf { it.isNotBlank() }?.let { "$it\u0000${s.artist.orEmpty()}" }

    /**
     * Whether the card comes to the front by itself at [now]: while it may show at all, and only
     * until [frontUntil] (set when the music starts, the track changes, or it is asked for).
     */
    fun cardFront(s: BluetoothMusicState, now: Long, frontUntil: Long): Boolean = now < frontUntil && s.active

    /** How long a gap in playing (a track change, the phone's updates in between) still counts as playing. */
    const val PLAYING_GAP_MS = 3_000L

    /** Playing, or was a moment ago: what the notice line follows, so it does not blink between tracks. */
    fun playingNow(s: BluetoothMusicState, now: Long): Boolean {
        if (!s.active) return false
        if (s.playback == "playing" || s.playback == "buffering") return true
        val seen = s.playingSeenAt ?: return false
        return now - seen < PLAYING_GAP_MS
    }

    fun cardVisible(s: BluetoothMusicState, now: Long): Boolean {
        if (!s.active || s.title.isNullOrBlank()) return false
        if (s.playback == "playing" || s.playback == "buffering") return true
        val seen = s.playingSeenAt ?: return false
        return now - seen < CARD_LINGER_MS
    }

    /** The position at [now]: the last reported one, moved on while playing, never past the end. */
    fun position(s: BluetoothMusicState, now: Long): Long? {
        val at = s.positionMs ?: return null
        val moved = if (s.playback == "playing" && s.positionAt > 0L) at + ((now - s.positionAt) * s.speed).toLong() else at
        val end = s.durationMs
        return moved.coerceAtLeast(0L).let { if (end != null && end > 0L) it.coerceAtMost(end) else it }
    }

    /** "3:05", or "1:02:09" from an hour. */
    fun clock(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        val h = total / 3600L
        val m = total % 3600L / 60L
        val sec = total % 60L
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(Locale.ROOT, "%d:%02d", m, sec)
    }


    /**
     * What each of the card's [rows] playlist rows shows: what plays next, from the track after the
     * current one, as indexes into the queue; null past the end. With no current track known, the
     * list starts at the top.
     */
    fun queueWindow(size: Int, current: Int?, rows: Int): List<Int?> {
        if (size <= 0 || rows <= 0) return emptyList()
        val start = if (current == null) 0 else current + 1
        return (start until start + rows).map { i -> i.takeIf { it in 0 until size } }
    }


    /**
     * The index in [queue] of the current track: by the session's active queue id when that item has
     * the playing title, else by title and artist. The Bluetooth app's active id does not always
     * point at the playing item (from an iPhone it can be another), so the title decides.
     */
    fun currentIndex(queue: List<QueueEntry>, activeQueueId: Long?, title: String?, artist: String?): Int? {
        if (activeQueueId != null) {
            val i = queue.indexOfFirst { it.queueId == activeQueueId }
            if (i >= 0 && (title.isNullOrBlank() || queue[i].title == title)) return i
        }
        if (title.isNullOrBlank()) return null
        val same = queue.indices.filter { queue[it].title == title }
        if (same.isEmpty()) return null
        return same.firstOrNull { artist.isNullOrBlank() || queue[it].artist.isNullOrBlank() || queue[it].artist == artist } ?: same.first()
    }

    /** media.now_playing for the phone's music. */
    fun nowPlayingJson(s: BluetoothMusicState, now: Long): JSONObject {
        val json = JSONObject()
            .put("source", "bluetooth")
            .put("device", s.device)
            .put("state", s.playback)
            .put("title", s.title)
            .put("artist", s.artist)
            .put("album", s.album)
            .put("has_art", s.hasArt)
            .put("queue_size", s.queue.size)
        position(s, now)?.let { json.put("position_seconds", it / 1000L) }
        s.durationMs?.takeIf { it > 0L }?.let { json.put("duration_seconds", it / 1000L) }
        return json
    }

    /**
     * The media.queue result for [queue]. Items are numbered from 1; with more than [max], the
     * window holds the current item and a few before it.
     */
    fun queueJson(queue: List<QueueEntry>, current: Int?, queueTitle: String?, max: Int = QUEUE_MAX): JSONObject {
        val json = JSONObject().put("available", queue.isNotEmpty()).put("count", queue.size)
        if (queue.isEmpty()) return json.put("items", JSONArray()).put("note", NO_QUEUE_NOTE)
        queueTitle?.takeIf { it.isNotBlank() }?.let { json.put("queue_title", it) }
        val start = if (queue.size <= max) 0 else ((current ?: 0) - 5).coerceIn(0, queue.size - max)
        val end = minOf(queue.size, start + max)
        val items = JSONArray()
        for (i in start until end) {
            val e = queue[i]
            items.put(JSONObject().put("index", i + 1).put("title", e.title).put("artist", e.artist).put("current", i == current))
        }
        json.put("items", items)
        current?.let { json.put("current_index", it + 1) }
        if (start > 0 || end < queue.size) json.put("note", "Showing items ${start + 1}-$end of ${queue.size}.")
        return json
    }

    /** The queue entry media.play_item asks for, numbered from 1 as in media.queue. */
    fun pickEntry(queue: List<QueueEntry>, params: JSONObject): Pair<Int, QueueEntry> {
        if (queue.isEmpty()) throw CommandFailure("unsupported", NO_QUEUE_NOTE)
        val raw = (params.opt("index") as? Number)?.toDouble()
        if (raw == null || raw % 1.0 != 0.0 || raw < 1.0 || raw > queue.size) {
            throw CommandFailure("invalid_params", "index must be an integer from 1 to ${queue.size}")
        }
        val i = raw.toInt()
        return i to queue[i - 1]
    }

    /** Whether a folder of the Bluetooth browse tree is the phone's now-playing list. */
    fun isNowPlayingFolder(mediaId: String?, title: String?): Boolean =
        listOfNotNull(mediaId, title).any { it.replace(' ', '_').contains("now_playing", ignoreCase = true) }
}
