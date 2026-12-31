package io.github.muserooms.music

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.music.bluetooth.MusicOrders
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
        return OtherPlayer.run(AndroidPlayer(controller), name, params, object : MusicOrders.Fade {
            override fun out(playing: () -> Boolean, stop: () -> Unit) = CallVolume.fadeOut(context, playing, stop)
            override fun cancel() = CallVolume.cancelFade()
        })
    }

    private class AndroidPlayer(private val controller: MediaController) : OtherPlayer {
        override val app: String get() = controller.packageName
        override val state get() = controller.playbackState?.let { OtherPlayer.State(it.state, it.actions, it.activeQueueItemId) }
        override val title get() = controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        override val artist get() = controller.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        override val queueTitle get() = controller.queueTitle?.toString()
        override val queue get() = controller.queue.orEmpty().map { item ->
            QueueEntry(
                title = item.description.title?.toString().orEmpty(),
                artist = item.description.subtitle?.toString()?.takeIf { it.isNotBlank() },
                queueId = item.queueId,
            )
        }
        private val controls get() = controller.transportControls
        override fun play() = controls.play()
        override fun pause() = controls.pause()
        override fun next() = controls.skipToNext()
        override fun previous() = controls.skipToPrevious()
        override fun restart() = controls.seekTo(0L)
        override fun playItem(id: Long) = controls.skipToQueueItem(id)
    }
}
