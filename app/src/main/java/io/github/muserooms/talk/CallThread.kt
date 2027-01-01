package io.github.muserooms.talk

import android.util.Log
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.link.ChatFile
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.subscribeChat
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * What Muse writes in the chat of a conversation while it goes on, for its captions, and what the owner said there. Over the control link and not
 * the call's own, so that nothing here can disturb the call. Never logs a text.
 */
internal class CallThread(
    private val session: () -> LinkSession?,
    private val speaking: () -> Boolean,
    /** Shows the message; false when it was spoken already. */
    private val show: (ThreadMessages.Message) -> Boolean,
    /** What the owner said, and whether nothing before it can have been missed. Null: not asked for. */
    private val heard: ((ThreadMessages.Heard, Boolean) -> Unit)?,
    /** Learns from the same events whether Muse is at work. */
    private val work: MuseAtWork? = null,
    /** See [ThreadMessages]. */
    private val device: String = "",
    private val pause: suspend (Long) -> Unit = ::delay,
    /** Gives each event of a chat until the connection ends. */
    private val subscribe: suspend (LinkSession, thread: String?, suspend (JSONObject) -> Unit) -> Unit =
        { link, thread, each -> link.subscribeChat(thread) { each(it) } },
) {
    /** Runs until cancelled. [thread]: null for the main chat. */
    suspend fun follow(thread: String?) = coroutineScope {
        val messages = ThreadMessages(thread, System.currentTimeMillis(), device, ChatFile::sentHere)
        var unbroken = true
        var failed = 0
        while (true) {
            val link = session()
            if (link != null) try {
                subscribe(link, thread) { event ->
                    failed = 0
                    work?.feed(event)
                    if (heard != null) for (said in messages.heard(event)) heard.invoke(said, unbroken)
                    messages.feed(event)?.let { m -> launch { if (m.media.isEmpty()) settle(); Log.i(TAG, if (show(m)) "message shown" else "message was spoken") } }
                }
            } catch (e: Exception) {
                e.throwIfStopped()
                Log.i(TAG, "chat not followed: ${e.javaClass.simpleName}")
            }
            work?.unknown()
            unbroken = false
            // Without a link nothing was asked, so the next look comes as soon as ever.
            if (link != null && failed < SLOWEST) failed++
            pause(AGAIN_MS * failed.coerceAtLeast(1))
        }
    }

    /** What Muse says comes as a message too, often before it is spoken to the end. */
    private suspend fun settle() {
        pause(SETTLE_MS)
        var left = SPEAKS_MS
        while (speaking() && left > 0) { pause(LOOK_MS); left -= LOOK_MS }
    }

    private companion object {
        const val TAG = "MuseRoomsChat"
        const val AGAIN_MS = 3_000L
        /** So many breaks in a row make the wait longer, up to 15 seconds. */
        const val SLOWEST = 5
        const val SETTLE_MS = 3_000L
        const val SPEAKS_MS = 20_000L
        const val LOOK_MS = 500L
    }
}
