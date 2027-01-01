package io.github.muserooms.talk

import io.github.muserooms.muse.protocol.LiveReplies
import io.github.muserooms.muse.protocol.LiveUsers
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.talk.pictures.PicturesInChat
import org.json.JSONObject

/**
 * Picks Muse's finished messages, and what the owner said ([heard]), out of the events of one chat, each once. [thread] is null for the main chat.
 * What is older than [since] (epoch ms) is no news. [ours]: the app wrote it there itself. Pure; feed one subscription in order.
 */
internal class ThreadMessages(
    thread: String?,
    private val since: Long,
    /** This device, as Muse's server names it in the words said to it. */
    private val device: String = "",
    private val ours: (String) -> Boolean = { false },
) {
    /** What the owner said. [here]: aloud, in a conversation with this device; else it may be typed on any other. */
    data class Heard(val text: String, val here: Boolean)

    class Message(val id: String, val text: String, val media: List<ChatMedia> = emptyList())

    private val main = thread == null
    private val replies = LiveReplies(thread)
    private val users = LiveUsers(thread)
    private val told = HashSet<String>()

    fun feed(event: JSONObject): Message? {
        val p = news(event) ?: return null
        if (event.optString("event") == PicturesInChat.EVENT) {
            val media = PicturesInChat.of(p).ifEmpty { return null }
            val id = p.optString("id")
            return if (told.add(id)) Message(id, "", media) else null
        }
        // Muse's notes to itself.
        if (p.optJSONObject("metadata")?.optBoolean("is_commentary") == true || p.optString("recipient").trim().equals("commentary", true)) return null
        val reply = replies.feed(event)?.takeIf { it.done } ?: return null
        val text = readable(reply.text)
        if (text.isEmpty() || !told.add(reply.messageId)) return null
        return Message(reply.messageId, text)
    }

    /** The owner's words in this event; most often none. The app's own requests in the chat are not theirs. */
    fun heard(event: JSONObject): List<Heard> {
        val p = news(event) ?: return emptyList()
        val said = try {
            users.feed(event)
        } catch (_: IllegalArgumentException) {
            // Longer than anybody speaks: only this one is left out, and the chat is followed on.
            return emptyList()
        }
        return said.filterNot(ours).map { sanitizeDisplayText(it).trim() }.filter { it.isNotEmpty() && !OWN.containsMatchIn(it) }
            .map { Heard(it, spokenHere(p)) }
    }

    private fun spokenHere(p: JSONObject): Boolean {
        val said = p.optJSONObject("chat_context") ?: return false
        return device.isNotEmpty() && said.opt("device_id") == device && (said.opt("voice_call_id") as? String).orEmpty().isNotEmpty()
    }

    /** What [event] carries, when it is new and of this chat. */
    private fun news(event: JSONObject): JSONObject? = event.optJSONObject("payload")
        ?.takeUnless { event.optLong("ts_ms", since) < since || main && it.optBoolean("is_thread") }

    companion object {
        /** As the captions show it: no widgets, no pictures (they come by themselves), no marks of emphasis, not endless. */
        fun readable(raw: String): String = sanitizeDisplayText(raw.replace(WIDGET, " ").replace(PICTURE, " "))
            .replace("**", "").replace(HEADING, "").replace(BLANKS, "\n").trim()
            .let { if (it.length > MOST) it.take(MOST).trimEnd() + "…" else it }

        /** How a scheduled notice and the news of an update begin. */
        private val OWN = Regex("""^\[(Echo Show|MuseRooms) """)
        private val WIDGET = Regex("""\s*\[\[hatch_widget:.*?(]]|$)\s*""", RegexOption.DOT_MATCHES_ALL)
        private val PICTURE = Regex("""!\[[^\]]*]\([^)]*\)""")
        private val HEADING = Regex("""(?m)^#{1,6}\s+""")
        /** The captions part their lines by an empty one. */
        private val BLANKS = Regex("""\n\s*\n+""")
        private const val MOST = 600
    }
}
