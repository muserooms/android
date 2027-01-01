package io.github.muserooms.talk

import android.os.SystemClock
import io.github.muserooms.muse.protocol.CallSilenceTimer
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Whether Muse works on something in the chat of a conversation (makes a picture, looks something up), from the chat's
 * own events: the silence meanwhile is a wait for Muse, not the end of the talk. [thread] is null for the main chat.
 */
internal class MuseAtWork(thread: String?, private val elapsedMs: () -> Long = SystemClock::elapsedRealtime) {
    private val main = thread == null
    /** When Muse last said that it works; null while it does not. */
    @Volatile private var saidAt: Long? = null

    fun feed(event: JSONObject) {
        if (event.optString("event") != "agent.status") return
        val p = event.optJSONObject("payload") ?: return
        if (p.has("is_thread") && p.optBoolean("is_thread") == main) return
        val doing = p.opt("activity_code") as? String ?: return
        saidAt = if (doing in RESTING) null else elapsedMs()
    }

    /** The connection is gone: what Muse does now is not known. */
    fun unknown() { saidAt = null }

    /** The word that it is done can get lost, so none counts for longer than [MOST_MS]. */
    fun now(): Boolean = saidAt?.let { elapsedMs() - it < MOST_MS } == true

    /** Keeps [silence] from being counted while Muse works. Runs until cancelled. */
    suspend fun hold(silence: CallSilenceTimer, pause: suspend (Long) -> Unit = ::delay) {
        while (true) {
            if (now()) silence.speech()
            pause(LOOK_MS)
        }
    }

    companion object {
        /** A picture or a clip takes Muse a minute or two. */
        const val MOST_MS = 5 * 60_000L
        private const val LOOK_MS = 1_000L
        private val RESTING = setOf("", "online", "idle", "out_of_credits", "completed", "failed", "errored", "cancelled", "canceled")
    }
}
