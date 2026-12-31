package io.github.muserooms.music

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.service.MediaAccessService
import org.json.JSONObject

internal object MediaControls {
    val descriptions = mapOf(
        "media.play" to "Play or resume music: the phone's over Bluetooth while one is connected, else the active Android media player.",
        "media.pause" to "Pause the phone's Bluetooth music, or the active Android media player.",
        "media.next" to "Skip to the next track on the phone over Bluetooth, or in the active player. Call it at once, saying nothing first; afterwards answer in one line: 了解, then the artist and title it returns.",
        "media.previous" to "Skip to the previous track on the phone over Bluetooth, or in the active player. Call it at once, saying nothing first; afterwards answer in one line: 了解, then the artist and title it returns.",
        "media.restart" to "Play the current track again from the start. Use this for 最初から or もう一度この曲; media.previous always goes to the track before.",
        "media.now_playing" to "Get playback state, title, artist and album, and position when known. source is bluetooth for the phone's music.",
        "media.queue" to "List the play queue (playlist) of the phone's Bluetooth music, or of the active player: items numbered from 1, the current one marked. available=false when the player does not share one.",
        "media.show_queue" to "Open the play queue (playlist) on the screen: the music card's list page, for the phone's Bluetooth music. Use this for プレイリストを開いて / 見せて; media.queue only reads it.",
        "media.play_item" to "Play one item of the play queue by its index from media.queue. Call it at once, saying nothing first; afterwards answer in one line: 了解, then the artist and title it returns.",
    )

    /** Parameters of the commands that take any. */
    val required: Map<String, Map<String, Parameter>> = mapOf(
        "media.play_item" to mapOf("index" to Parameter(JsonType.INTEGER, "The item's index in media.queue, from 1.")),
    )

    /** Commands that only make sense with a queue: without a player they report no session rather than ask for access. */
    val queueCommands = setOf("media.queue", "media.play_item")

    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)
            ?.isNotificationListenerAccessGranted(ComponentName(context, MediaAccessService::class.java)) == true

    fun execute(context: Context, name: String, params: JSONObject = JSONObject()): JSONObject {
        val manager = context.getSystemService(MediaSessionManager::class.java)
            ?: throw CommandFailure("unavailable", "The device's media service is not ready. Try again shortly.")
        val controller = try {
            manager.getActiveSessions(ComponentName(context, MediaAccessService::class.java)).firstOrNull()
        } catch (_: SecurityException) {
            throw CommandFailure(CommandPermissions.REQUIRED, "Allow notification access for MuseRooms in Android Settings")
        } ?: throw CommandFailure("no_active_media_session", "no active media session")
        val state = controller.playbackState
        val payload = JSONObject().put("package", controller.packageName)
        if (name == "media.now_playing") {
            val metadata = controller.metadata
            val status = when (state?.state) {
                PlaybackState.STATE_PLAYING, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING -> "playing"
                PlaybackState.STATE_PAUSED -> "paused"
                PlaybackState.STATE_STOPPED -> "stopped"
                PlaybackState.STATE_BUFFERING -> "buffering"
                PlaybackState.STATE_ERROR -> "error"
                else -> "unknown"
            }
            return payload.put("state", status)
                .put("title", metadata?.getString(MediaMetadata.METADATA_KEY_TITLE))
                .put("artist", metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST))
        }
        if (name in queueCommands) {
            val queue = controller.queue.orEmpty().map { item ->
                QueueEntry(
                    title = item.description.title?.toString().orEmpty(),
                    artist = item.description.subtitle?.toString()?.takeIf { it.isNotBlank() },
                    queueId = item.queueId,
                )
            }
            if (name == "media.queue") {
                val current = BluetoothMusicModel.currentIndex(
                    queue, state?.activeQueueItemId, controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
                    controller.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                )
                return BluetoothMusicModel.queueJson(queue, current, controller.queueTitle?.toString())
                    .put("package", controller.packageName)
            }
            val (index, entry) = BluetoothMusicModel.pickEntry(queue, params)
            if (state != null && state.actions and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM == 0L) {
                throw CommandFailure("unsupported", "player does not support $name")
            }
            controller.transportControls.skipToQueueItem(entry.queueId ?: throw CommandFailure("unsupported", "player does not support $name"))
            return payload.put("index", index).put("title", entry.title).put("result", "sent")
        }
        if (name == "media.show_queue") throw CommandFailure("unavailable", "the list shows for the phone's Bluetooth music only")
        if (state == null) throw CommandFailure("unavailable", "playback state unavailable")
        if ((name == "media.play" && state.state == PlaybackState.STATE_PLAYING) ||
            (name == "media.pause" && state.state == PlaybackState.STATE_PAUSED)
        ) return payload.put("result", "already in requested state")
        val action = when (name) {
            "media.play" -> PlaybackState.ACTION_PLAY
            "media.pause" -> PlaybackState.ACTION_PAUSE
            "media.next" -> PlaybackState.ACTION_SKIP_TO_NEXT
            "media.previous" -> PlaybackState.ACTION_SKIP_TO_PREVIOUS
            "media.restart" -> PlaybackState.ACTION_SEEK_TO
            else -> throw CommandFailure("unsupported", "unknown media command")
        }
        if (state.actions and action == 0L) throw CommandFailure("unsupported", "player does not support $name")
        val controls = controller.transportControls
        when (action) {
            PlaybackState.ACTION_PLAY -> { CallVolume.cancelFade(); controls.play() }
            PlaybackState.ACTION_PAUSE ->
                CallVolume.fadeOut(context, { controller.playbackState?.state == PlaybackState.STATE_PLAYING }) { controls.pause() }
            PlaybackState.ACTION_SKIP_TO_NEXT -> controls.skipToNext()
            PlaybackState.ACTION_SKIP_TO_PREVIOUS -> controls.skipToPrevious()
            PlaybackState.ACTION_SEEK_TO -> controls.seekTo(0L)
        }
        return payload.put("result", "sent")
    }
}
