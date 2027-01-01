package io.github.muserooms.talk

import io.github.muserooms.link.ChatFile
import io.github.muserooms.notice.NoticeControls
import io.github.muserooms.words.SameWords
import java.time.LocalTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadMessagesTest {
    private val messages = ThreadMessages(null, since = 1_000)
    private var seq = 0

    private fun event(id: String, text: String, name: String = "message.assistant", at: Long = 2_000, change: JSONObject.() -> Unit = {}) =
        messages.feed(JSONObject().put("type", "event").put("event", name).put("ts_ms", at).put("seq", ++seq)
            .put("payload", JSONObject().put("message_id", id).put("content", text).put("is_thread", false).apply(change)))?.text

    @Test
    fun `pictures come once as a message of their own, and not as the marks of a text`() {
        val payload = JSONObject("{\"id\":\"p\",\"is_thread\":false,\"data\":{\"images\":[{\"path\":\"vm://workspace/cat.webp\",\"mime\":\"image/webp\"}]}}")
        fun send() = messages.feed(JSONObject().put("type", "event").put("event", "delta.presentation").put("ts_ms", 2_000).put("seq", ++seq).put("payload", payload))
        assertEquals(listOf("workspace/cat.webp"), send()?.media?.map { it.source })
        assertNull(send())
        payload.put("id", "q").put("is_thread", true)
        assertNull("another thread", send())
        payload.put("is_thread", false).put("data", JSONObject().put("type", "voice_call"))
        assertNull("no picture", send())
        assertEquals("Here it is.", event("t", "Here it is. ![cat](vm://workspace/cat.webp)"))
        assertNull("nothing but the picture", event("u", "![cat](vm://workspace/cat.webp)"))
    }

    @Test
    fun `a finished message comes once`() {
        assertNull(event("a", "Hel", "delta.text_append") { put("text", "Hel") })
        assertEquals("Hello", event("a", "Hello"))
        assertNull(event("a", "Hello"))
    }

    @Test
    fun `old messages, other threads, the user's words and notes do not count`() {
        assertNull(event("a", "old", at = 500))
        assertNull(event("b", "other") { put("is_thread", true) })
        assertNull(event("c", "mine", "message.user"))
        assertNull(event("d", "note") { put("metadata", JSONObject().put("is_commentary", true)) })
    }

    @Test
    fun `the owner's new words in this chat are heard once`() {
        fun heard(id: String, text: String, at: Long = 2_000, name: String = "message.user", thread: Boolean = false) =
            messages.heard(JSONObject().put("type", "event").put("event", name).put("ts_ms", at).put("seq", ++seq)
                .put("payload", JSONObject().put("message_id", id).put("content", text).put("is_thread", thread))).map { it.text }
        assertEquals(listOf("バイバイ"), heard("u1", " バイバイ "))
        assertEquals(emptyList<String>(), heard("u1", "バイバイ"))
        assertEquals(emptyList<String>(), heard("n1", NoticeControls.message(NoticeControls.Notice("news", LocalTime.of(8, 0), LocalTime.of(9, 0), emptySet(), "left", "card", "news", null))))
        assertEquals(emptyList<String>(), heard("u2", "バイバイ", at = 500))
        assertEquals(emptyList<String>(), heard("u3", "バイバイ", thread = true))
        assertEquals(emptyList<String>(), heard("m1", "バイバイ", name = "message.assistant"))
    }

    @Test
    fun `neither what the app wrote nor an endless text is heard, and what follows is`() {
        val messages = ThreadMessages(null, 1_000, ours = ChatFile::sentHere)
        fun heard(id: String, text: String) = messages.heard(JSONObject().put("type", "event").put("event", "message.user").put("ts_ms", 2_000).put("seq", ++seq)
            .put("payload", JSONObject().put("message_id", id).put("content", text))).map { it.text }
        ChatFile.remember("This is the recording of a call.\n\nWrite a summary.")
        assertEquals(emptyList<String>(), heard("u1", "This is the recording of a call.\nWrite a summary. "))
        assertEquals(emptyList<String>(), heard("u2", "x".repeat(70_000)))
        assertEquals(listOf("This is it"), heard("u3", "This is it"))
    }

    /** As Muse's server tells it: the words of a voice call name the device and the call. */
    @Test
    fun `what was said to this device is told from what came from elsewhere`() {
        val messages = ThreadMessages(null, 1_000, device = "gadget-123abc")
        fun here(id: String, context: String?) = messages.heard(JSONObject().put("type", "event").put("event", "message.user").put("ts_ms", 2_000).put("seq", ++seq)
            .put("payload", JSONObject().put("message_id", id).put("content", "発信").apply { context?.let { put("chat_context", JSONObject(it)) } })).single().here
        assertTrue(here("a", """{"device_id":"gadget-123abc","voice_call_id":"call-1"}"""))
        assertFalse("typed here", here("b", """{"device_id":"gadget-123abc","voice_call_id":null}"""))
        assertFalse("said to another", here("c", """{"device_id":"gadget-456def","voice_call_id":"call-2"}"""))
        assertFalse(here("d", null))
        assertFalse("a device without a name", ThreadMessages(null, 1_000).heard(JSONObject().put("type", "event").put("event", "message.user").put("ts_ms", 2_000).put("seq", ++seq)
            .put("payload", JSONObject().put("message_id", "e").put("content", "発信").put("chat_context", JSONObject("""{"device_id":"","voice_call_id":"call"}""")))).single().here)
    }

    @Test
    fun `marks and widgets are left out`() {
        assertEquals("Title\nIt is done now", ThreadMessages.readable("## Title\n\nIt is **done** [[hatch_widget:x]] now"))
        assertEquals("", ThreadMessages.readable("[[hatch_widget:x]]"))
        assertEquals(601, ThreadMessages.readable("x".repeat(900)).length)
    }

    @Test
    fun `the same words are found though they differ a little`() {
        val said = listOf("明日は晴れです。", "最高気温は14度になりそうですよ。")
        assertTrue(SameWords.covered("明日は晴れ、最高気温は14度になりそうです", said))
        assertFalse(SameWords.covered("牛乳を買い物リストに入れました", said))
        assertTrue(SameWords.covered("OK", listOf("ok!")))
        assertFalse(SameWords.covered("はい", emptyList()))
    }
}
