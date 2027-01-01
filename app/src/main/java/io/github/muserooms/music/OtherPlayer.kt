package io.github.muserooms.music

import android.media.session.PlaybackState
import io.github.muserooms.muse.protocol.CommandFailure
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
        /** Runs [command] on [player]. */
        fun run(player: OtherPlayer, command: MediaCommand, params: JSONObject, fade: MusicFade): JSONObject = when (command) {
            MediaCommand.NOW_PLAYING -> told(player).put("state", playing(player.state)).put("title", player.title).put("artist", player.artist)
            MediaCommand.QUEUE -> player.queue.let { queue ->
                MusicModel.queueJson(queue, MusicModel.currentIndex(queue, player.state?.activeItem, player.title, player.artist), player.queueTitle)
                    .put("package", player.app)
            }
            MediaCommand.PLAY_ITEM -> playItem(player, params)
            MediaCommand.SHOW_QUEUE -> throw CommandFailure("unavailable", "the list shows for the phone's Bluetooth music only")
            MediaCommand.PLAY -> if (ready(player).playback == PlaybackState.STATE_PLAYING) already(player) else
                press(player, command, PlaybackState.ACTION_PLAY) { fade.cancel(); player.play() }
            MediaCommand.PAUSE -> if (ready(player).playback == PlaybackState.STATE_PAUSED) already(player) else
                press(player, command, PlaybackState.ACTION_PAUSE) { fade.out({ player.state?.playback == PlaybackState.STATE_PLAYING }) { player.pause() } }
            MediaCommand.NEXT -> press(player, command, PlaybackState.ACTION_SKIP_TO_NEXT, player::next)
            MediaCommand.PREVIOUS -> press(player, command, PlaybackState.ACTION_SKIP_TO_PREVIOUS, player::previous)
            MediaCommand.RESTART -> press(player, command, PlaybackState.ACTION_SEEK_TO, player::restart)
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
            if (id == null || (state != null && (state.can and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM) == 0L)) throw cannot(MediaCommand.PLAY_ITEM)
            player.playItem(id)
            return told(player).put("index", index).put("title", entry.title).put("result", "sent")
        }

        private fun ready(player: OtherPlayer) = player.state ?: throw CommandFailure("unavailable", "playback state unavailable")

        private fun already(player: OtherPlayer) = told(player).put("result", "already in requested state")

        /** [action] is the one the player must be able to do. */
        private fun press(player: OtherPlayer, command: MediaCommand, action: Long, press: () -> Unit): JSONObject {
            if ((ready(player).can and action) == 0L) throw cannot(command)
            press()
            return told(player).put("result", "sent")
        }

        private fun cannot(command: MediaCommand) = CommandFailure("unsupported", "player does not support ${command.wire}")
    }
}
