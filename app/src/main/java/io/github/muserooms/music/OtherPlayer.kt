package io.github.muserooms.music

import android.media.session.PlaybackState
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.music.bluetooth.MusicOrders
import org.json.JSONObject

/** A player app on this device, for when no phone brings its music. */
internal interface OtherPlayer {
    /** [playback] is one of [PlaybackState]'s states, and [can] its actions. */
    class State(val playback: Int, val can: Long, val activeItem: Long)

    /** Its package name. */
    val app: String
    /** Null while it tells none. */
    val state: State?
    val title: String?
    val artist: String?
    val queue: List<QueueEntry>
    val queueTitle: String?
    fun play()
    fun pause()
    fun next()
    fun previous()
    fun restart()
    fun playItem(id: Long)

    companion object {
        /** Runs the media command [name] on [player]. */
        fun run(player: OtherPlayer, name: String, params: JSONObject, fade: MusicOrders.Fade): JSONObject = when (name) {
            "media.now_playing" -> told(player).put("state", playing(player.state)).put("title", player.title).put("artist", player.artist)
            "media.queue" -> player.queue.let { queue ->
                MusicModel.queueJson(queue, MusicModel.currentIndex(queue, player.state?.activeItem, player.title, player.artist), player.queueTitle)
                    .put("package", player.app)
            }
            "media.play_item" -> playItem(player, params)
            "media.show_queue" -> throw CommandFailure("unavailable", "the list shows for the phone's Bluetooth music only")
            else -> press(player, name, fade)
        }

        private fun told(player: OtherPlayer) = JSONObject().put("package", player.app)

        private fun playing(state: State?) = when (state?.playback) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING -> "playing"
            PlaybackState.STATE_PAUSED -> "paused"
            PlaybackState.STATE_STOPPED -> "stopped"
            PlaybackState.STATE_BUFFERING -> "buffering"
            PlaybackState.STATE_ERROR -> "error"
            else -> "unknown"
        }

        private fun playItem(player: OtherPlayer, params: JSONObject): JSONObject {
            val (index, entry) = MusicModel.pickEntry(player.queue, params)
            val state = player.state
            val id = entry.queueId
            if (id == null || (state != null && state.can and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM == 0L)) throw cannot("media.play_item")
            player.playItem(id)
            return told(player).put("index", index).put("title", entry.title).put("result", "sent")
        }

        private fun press(player: OtherPlayer, name: String, fade: MusicOrders.Fade): JSONObject {
            val state = player.state ?: throw CommandFailure("unavailable", "playback state unavailable")
            if ((name == "media.play" && state.playback == PlaybackState.STATE_PLAYING) ||
                (name == "media.pause" && state.playback == PlaybackState.STATE_PAUSED)
            ) return told(player).put("result", "already in requested state")
            val (action, press) = when (name) {
                "media.play" -> PlaybackState.ACTION_PLAY to { fade.cancel(); player.play() }
                "media.pause" -> PlaybackState.ACTION_PAUSE to { fade.out({ player.state?.playback == PlaybackState.STATE_PLAYING }) { player.pause() } }
                "media.next" -> PlaybackState.ACTION_SKIP_TO_NEXT to player::next
                "media.previous" -> PlaybackState.ACTION_SKIP_TO_PREVIOUS to player::previous
                "media.restart" -> PlaybackState.ACTION_SEEK_TO to player::restart
                else -> throw CommandFailure("unsupported", "unknown media command")
            }
            if (state.can and action == 0L) throw cannot(name)
            press()
            return told(player).put("result", "sent")
        }

        private fun cannot(name: String) = CommandFailure("unsupported", "player does not support $name")
    }
}
