package io.github.muserooms.music.bluetooth

import io.github.muserooms.muse.protocol.CommandFailure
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
     * Runs media command [name] on the phone's music. Returns null when no phone is connected,
     * so the caller can use the Android media player instead.
     */
    fun execute(name: String, params: JSONObject): JSONObject? {
        val s = state.value
        val c = session()
        if (!s.active || c == null) return null
        val now = now()
        when (name) {
            "media.now_playing" -> return MusicModel.nowPlayingJson(s, now)
            "media.queue" -> return MusicModel.queueJson(s.queue, current(s), s.queueTitle)
                .put("source", "bluetooth").put("device", s.device)
            "media.show_queue" -> {
                val out = JSONObject().put("source", "bluetooth").put("device", s.device)
                if (s.queue.isEmpty()) return out.put("available", false).put("result", "the phone shares no list")
                asked.showQueue(now)
                return out.put("result", "shown").put("count", s.queue.size)
            }
        }
        orders.counted()
        val payload = JSONObject().put("source", "bluetooth").put("device", s.device)
        val controls = c.controls
        when (name) {
            "media.play" -> {
                if (s.playback == "playing" && !orders.stopping.value) {
                    // Asked for all the same: the screen shows it.
                    showPlayer()
                    return payload.put("result", "already in requested state")
                }
                orders.play(c)
            }
            "media.pause" -> {
                if (s.playback == "paused") {
                    asked.voicePaused.value = true
                    return payload.put("result", "already in requested state")
                }
                orders.pause(c)
            }
            "media.next" -> {
                controls.next()
                queueTitle(s, +1)?.let { payload.put("title", it) }
            }
            "media.previous" -> {
                // The phone takes "previous" as "from the start" a few seconds into a track; then a
                // second one goes to the track before, so "前の曲" never just replays this one.
                val sentAt = now()
                val startPos = MusicModel.position(s, now)
                controls.previous()
                if (restartedInstead(s.title, startPos, sentAt)) controls.previous()
                queueTitle(s, -1)?.let { payload.put("title", it) }
            }
            "media.restart" -> {
                val pos = MusicModel.position(s, now)
                // Near the start the phone's "previous" would go to the track before.
                if (pos != null && pos < PHONE_RESTART_MS) return payload.put("result", "already at the start")
                controls.previous()
                s.title?.let { payload.put("title", it) }
                s.artist?.takeIf { it.isNotBlank() }?.let { payload.put("artist", it) }
            }
            "media.play_item" -> {
                val (index, entry) = MusicModel.pickEntry(s.queue, params)
                when {
                    entry.queueId != null -> controls.playQueueItem(entry.queueId)
                    entry.mediaId != null -> controls.playMediaId(entry.mediaId)
                    else -> throw CommandFailure("unsupported", "the phone cannot play this item")
                }
                payload.put("index", index).put("title", entry.title)
            }
            else -> return null
        }
        if (name == "media.pause") asked.voicePaused.value = true else showPlayer()
        // A track change: wait a moment for the phone to report the new track, so Muse can name its
        // title and artist (the queue often holds titles only). Off the main thread, as all callers are.
        if (name == "media.next" || name == "media.previous" || name == "media.play_item") {
            val changed = awaitTrackChange(s.title)
            if (changed != null) {
                payload.put("title", changed.title)
                changed.artist?.takeIf { it.isNotBlank() }?.let { payload.put("artist", it) }
            }
        }
        return payload.put("result", "sent")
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
        /** A phone's "previous" goes to the start of the track after about this far into it. */
        const val PHONE_RESTART_MS = 3_000L
        const val RESTART_WAIT_MS = 1_500L
        const val TRACK_WAIT_MS = 2_000L
    }
}
