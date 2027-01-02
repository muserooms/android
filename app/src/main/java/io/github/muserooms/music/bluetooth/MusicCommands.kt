package io.github.muserooms.music.bluetooth

import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.music.MediaCommand
import io.github.muserooms.music.MusicAsked
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.MusicState
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** Muse's media commands on the phone's music. They wait for the phone's answer, so never on the main thread. */
internal class MusicCommands(
    private val state: StateFlow<MusicState>,
    private val session: () -> MusicSession?,
    private val orders: MusicOrders,
    private val asked: MusicAsked,
    private val now: () -> Long,
    private val sleep: (Long) -> Unit,
) {
    /**
     * Runs [command] on the phone's music. Returns null when no phone is connected,
     * so the caller can use the Android media player instead.
     */
    fun execute(command: MediaCommand, params: JSONObject): JSONObject? {
        val s = state.value
        val c = session()
        if (!s.active || c == null) return null
        return when (command) {
            MediaCommand.NOW_PLAYING -> MusicModel.nowPlayingJson(s, now())
            MediaCommand.QUEUE -> MusicModel.queueJson(s.queue, current(s), s.queueTitle).fromPhone(s)
            MediaCommand.SHOW_QUEUE -> showQueue(s)
            MediaCommand.PLAY -> order(s) { play(s, c) }
            MediaCommand.PAUSE -> order(s) { pause(s, c) }
            MediaCommand.RESTART -> order(s) { told -> restart(s, c.controls, told) }
            MediaCommand.NEXT -> toTrack(s) { told -> next(s, c.controls, told) }
            MediaCommand.PREVIOUS -> toTrack(s) { told -> previous(s, c.controls, told) }
            MediaCommand.PLAY_ITEM -> toTrack(s) { told -> playItem(s, c.controls, params, told) }
        }
    }

    private fun JSONObject.fromPhone(s: MusicState) = put("source", "bluetooth").put("device", s.device)

    private fun showQueue(s: MusicState): JSONObject {
        val out = JSONObject().fromPhone(s)
        if (s.queue.isEmpty()) return out.put("available", false).put("result", "the phone shares no list")
        asked.showQueue(now())
        return out.put("result", "shown").put("count", s.queue.size)
    }

    /** Muse wants the music to do something, other than only to look at it. [run] adds to what she is told, and returns the result. */
    private fun order(s: MusicState, run: (told: JSONObject) -> String): JSONObject {
        orders.counted()
        val told = JSONObject().fromPhone(s)
        return told.put("result", run(told))
    }

    private fun play(s: MusicState, c: MusicSession): String {
        val plays = s.playback == "playing" && !orders.stopping.value
        if (!plays) orders.play(c)
        // Asked for all the same when it plays already: the screen shows it.
        showPlayer()
        return if (plays) ALREADY else SENT
    }

    private fun pause(s: MusicState, c: MusicSession): String {
        val paused = s.playback == "paused"
        if (!paused) orders.pause(c)
        asked.voicePaused.value = true
        return if (paused) ALREADY else SENT
    }

    private fun restart(s: MusicState, controls: MusicControls, told: JSONObject): String {
        val pos = MusicModel.position(s, now())
        // Near the start the phone's "previous" would go to the track before.
        if (pos != null && pos < PHONE_RESTART_MS) return "already at the start"
        controls.previous()
        s.title?.let { told.put("title", it) }
        s.artist?.takeIf { it.isNotBlank() }?.let { told.put("artist", it) }
        showPlayer()
        return SENT
    }

    /**
     * After [go] the phone plays another track. It takes a moment to report it; then Muse can name its title and artist
     * (the queue often holds titles only).
     */
    private fun toTrack(s: MusicState, go: (told: JSONObject) -> Unit): JSONObject = order(s) { told ->
        go(told)
        showPlayer()
        awaitTrackChange(s.title)?.let { changed ->
            told.put("title", changed.title)
            changed.artist?.takeIf { it.isNotBlank() }?.let { told.put("artist", it) }
        }
        SENT
    }

    private fun next(s: MusicState, controls: MusicControls, told: JSONObject) {
        controls.next()
        queueTitle(s, +1)?.let { told.put("title", it) }
    }

    /**
     * The phone takes "previous" as "from the start" a few seconds into a track; then a second one goes to the track
     * before, so "前の曲" never just replays this one.
     */
    private fun previous(s: MusicState, controls: MusicControls, told: JSONObject) {
        val sentAt = now()
        val startPos = MusicModel.position(s, sentAt)
        controls.previous()
        if (restartedInstead(s.title, startPos, sentAt)) controls.previous()
        queueTitle(s, -1)?.let { told.put("title", it) }
    }

    private fun playItem(s: MusicState, controls: MusicControls, params: JSONObject, told: JSONObject) {
        val (index, entry) = MusicModel.pickEntry(s.queue, params)
        when {
            entry.queueId != null -> controls.playQueueItem(entry.queueId)
            entry.mediaId != null -> controls.playMediaId(entry.mediaId)
            else -> throw CommandFailure("unsupported", "the phone cannot play this item")
        }
        told.put("index", index).put("title", entry.title)
    }

    /** Shows the player for [ms] (its usual time when null), in a conversation too. False when no phone's music is there. */
    fun showPlayer(ms: Long? = null): Boolean {
        if (!state.value.active) return false
        asked.showPlayer(ms)
        return true
    }

    /**
     * After a "previous" sent at [sentAt]: true when the phone went back to the start of the
     * same track ([title]) instead of to the track before. A new title means it moved on.
     */
    private fun restartedInstead(title: String?, startPos: Long?, sentAt: Long): Boolean {
        val until = sentAt + RESTART_WAIT_MS
        while (now() < until) {
            val s = state.value
            if (!s.title.isNullOrBlank() && s.title != title) return false
            val pos = s.positionMs
            if (s.positionAt > sentAt && pos != null && pos < PHONE_RESTART_MS &&
                (startPos == null || startPos >= PHONE_RESTART_MS)) return true
            sleep(80L)
        }
        // No word from the phone: judge by where the track was.
        return startPos == null || startPos >= PHONE_RESTART_MS
    }

    /** The new track once the phone reports one other than [before], or null after [TRACK_WAIT_MS]. */
    private fun awaitTrackChange(before: String?): MusicState? {
        val until = now() + TRACK_WAIT_MS
        while (now() < until) {
            val s = state.value
            if (!s.title.isNullOrBlank() && s.title != before) return s
            sleep(100L)
        }
        return null
    }

    /** The title [step] places from the current track in the queue, when the queue knows it. */
    private fun queueTitle(s: MusicState, step: Int): String? =
        current(s)?.let { s.queue.getOrNull(it + step)?.title }?.takeIf { it.isNotBlank() }

    private fun current(s: MusicState) =
        MusicModel.currentIndex(s.queue, s.activeQueueId, s.title, s.artist)

    private companion object {
        const val SENT = "sent"
        const val ALREADY = "already in requested state"

        /** A phone's "previous" goes to the start of the track after about this far into it. */
        const val PHONE_RESTART_MS = 3_000L
        const val RESTART_WAIT_MS = 1_500L
        const val TRACK_WAIT_MS = 2_000L
    }
}
