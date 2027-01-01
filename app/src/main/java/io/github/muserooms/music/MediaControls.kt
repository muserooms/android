package io.github.muserooms.music

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.service.MediaAccessService
import org.json.JSONObject

/** The player app that is active on this device ([OtherPlayer]). */
internal object MediaControls {
    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)
            ?.isNotificationListenerAccessGranted(ComponentName(context, MediaAccessService::class.java)) == true

    fun execute(context: Context, fade: MusicFade, command: MediaCommand, params: JSONObject = JSONObject()): JSONObject {
        val manager = context.getSystemService(MediaSessionManager::class.java)
            ?: throw CommandFailure("unavailable", "The device's media service is not ready. Try again shortly.")
        val controller = try {
            manager.getActiveSessions(ComponentName(context, MediaAccessService::class.java)).firstOrNull()
        } catch (_: SecurityException) {
            throw CommandFailure(CommandPermissions.REQUIRED, "Allow notification access for MuseRooms in Android Settings")
        } ?: throw CommandFailure("no_active_media_session", "no active media session")
        return OtherPlayer.run(AndroidPlayer(controller), command, params, fade)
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
