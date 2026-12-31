package io.github.muserooms.music.bluetooth

import android.graphics.Bitmap
import android.media.MediaMetadata
import io.github.muserooms.music.MusicState
import io.github.muserooms.music.QueueEntry

/** A connection to the Bluetooth app's media service, which has the phone's player in it. Used on the main thread. */
internal interface MusicBinding : MusicFolders.Tree {
    /** Throws a [RuntimeException] when the service cannot be bound. */
    fun connect()
    /** The phone's player, once connected. Throws a [RuntimeException] when the service gives none. */
    fun session(): MusicSession
    fun disconnect()
}

/** What the media service and its session tell, on the main thread. */
internal interface MusicEvents {
    fun connected()
    fun suspended()
    fun failed()
    /** The phone said something about its playing. */
    fun said()
    /** The track, the queue or its title is another. */
    fun changed()
    /** The session is over. */
    fun ended()
}

/** The phone's player: what it says, and the buttons to press. */
internal interface MusicSession {
    val controls: MusicControls
    fun follow()
    fun unfollow()
    fun read(): MusicReading
}

/** The buttons of the phone's player. Binder calls, from any thread. */
internal interface MusicControls {
    fun play()
    fun pause()
    fun next()
    fun previous()
    fun playQueueItem(id: Long)
    fun playMediaId(id: String)
}

/** What the phone's player says at one moment. */
internal class MusicReading(
    val track: MusicTrack? = null,
    val playback: PlaybackReport? = null,
    val queue: List<QueueEntry> = emptyList(),
    val queueTitle: String? = null,
)

/** The phone's playback state; [state] is one of Android's PlaybackState. */
internal class PlaybackReport(
    val state: Int,
    val positionMs: Long,
    val at: Long,
    val speed: Float,
    val activeQueueId: Long? = null,
)

/** The metadata of a track, by the keys of Android's [MediaMetadata]; a phone leaves out what it does not know. */
internal interface MusicTrack {
    fun text(key: String): String?
    fun number(key: String): Long
    fun picture(key: String): Bitmap?
    /** What Android itself would show for the track. */
    val shownTitle: String?
    val icon: Bitmap?
    val iconUri: String?
}

internal val MusicTrack.lengthMs: Long? get() = number(MediaMetadata.METADATA_KEY_DURATION).takeIf { it > 0L }

/** The first of [keys] that says something. */
internal fun MusicTrack.words(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { k -> text(k)?.takeIf { it.isNotBlank() } }

/**
 * What the screen shows of [reading] (null without a session). [folder]: the now-playing folder's items, for phones
 * whose session has no queue.
 */
internal fun musicState(
    reading: MusicReading?, phone: AudioPhone, heard: MusicWord.Heard, hasArt: Boolean, folder: List<QueueEntry>,
): MusicState {
    val track = reading?.track
    return MusicState(
        session = reading != null,
        phoneConnected = phone.connected,
        device = phone.name,
        playback = heard.playback,
        title = track?.words(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: track?.shownTitle?.takeIf { it.isNotBlank() },
        artist = track?.words(
            MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
        ),
        album = track?.words(MediaMetadata.METADATA_KEY_ALBUM),
        durationMs = track?.lengthMs,
        positionMs = heard.positionMs,
        positionAt = heard.positionAt,
        speed = heard.speed,
        hasArt = hasArt,
        queue = reading?.queue.orEmpty().ifEmpty { if (reading != null) folder else emptyList() },
        queueTitle = reading?.queueTitle,
        activeQueueId = reading?.playback?.activeQueueId,
    )
}
