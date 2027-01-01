package io.github.muserooms.talk

import io.github.muserooms.link.closedSession
import io.github.muserooms.muse.protocol.LinkSession
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Following the chat of a conversation: how long, what is passed on, and when. Which messages count is in [ThreadMessagesTest]. */
class CallThreadTest {
    private val shown = mutableListOf<String>()
    private val heard = mutableListOf<Pair<String, Boolean>>()
    private val waits = mutableListOf<Long>()
    private var session: LinkSession? = closedSession()
    private var speaksFor = 0
    private var seq = 0
    /** The conversation ends after so many tries to follow its chat. */
    private var tries = 5

    private fun event(id: String, text: String, name: String) = JSONObject().put("type", "event").put("event", name)
        .put("ts_ms", System.currentTimeMillis() + 60_000).put("seq", ++seq)
        .put("payload", JSONObject().put("message_id", id).put("content", text).put("is_thread", false))

    private fun follow(listens: Boolean = true, subscribe: suspend (tried: Int, suspend (JSONObject) -> Unit) -> Unit) {
        var tried = 0
        untilItEnds {
            CallThread({ next() }, { speaksFor-- > 0 }, { shown += it.text; true }, if (listens) { said, first -> heard += said.text to first } else null,
                pause = { waits += it; yield() }) { _, _, each -> subscribe(tried++, each) }.follow(null)
        }
    }

    private var looked = 0
    private fun next(): LinkSession? = if (looked++ < tries) session else throw CancellationException("the conversation is over")

    private fun untilItEnds(follow: suspend () -> Unit) {
        looked = 0
        assertThrows(CancellationException::class.java) { runBlocking { follow() } }
    }

    @Test
    fun `what Muse writes is shown, and what the owner says is heard`() {
        follow { tried, each -> if (tried == 0) { each(event("m", "Hello", "message.assistant")); each(event("u", "Bye", "message.user")) } }
        assertEquals(listOf("Hello"), shown)
        assertEquals(listOf("Bye" to true), heard)
    }

    /** After a break something may have been missed, so the words are not taken for all that was said. */
    @Test
    fun `a connection that ends is made again, as long as the conversation goes on`() {
        var made = 0
        tries = 9
        follow { tried, each ->
            made++
            if (tried == 1) each(event("u", "Bye", "message.user"))
            throw IOException("closed")
        }
        assertEquals(9, made)
        assertEquals(listOf("Bye" to false), heard)
        assertEquals("less often while it fails, until something comes", listOf(3, 3, 6, 9, 12, 15, 15, 15, 15).map { it * 1_000L }, waits)
    }

    @Test
    fun `without a link it only waits for one`() {
        session = null
        follow { _, _ -> error("there is nothing to ask") }
        assertEquals(List(5) { 3_000L }, waits)
    }

    @Test
    fun `a message waits until Muse has spoken, but not forever`() {
        tries = 100
        speaksFor = 3
        follow { tried, each -> if (tried == 0) each(event("m", "Hello", "message.assistant")) }
        assertEquals(3, waits.count { it == 500L })
        waits.clear()
        speaksFor = Int.MAX_VALUE
        follow { tried, each -> if (tried == 0) each(event("m", "Hello again", "message.assistant")) }
        assertEquals("20 seconds", 40, waits.count { it == 500L })
        assertEquals(listOf("Hello", "Hello again"), shown)
    }

    @Test
    fun `the owner's words are left alone where nobody asks for them`() {
        follow(listens = false) { tried, each -> if (tried == 0) each(event("u", "Bye", "message.user")) }
        assertTrue(heard.isEmpty() && shown.isEmpty())
    }

    @Test
    fun `it learns when Muse is at work, until the connection ends`() {
        val work = MuseAtWork(null) { 0L }
        val seen = mutableListOf<Boolean>()
        untilItEnds {
            CallThread({ next() }, { false }, { true }, null, work, pause = { seen += work.now() }) { _, _, each ->
                each(JSONObject().put("event", "agent.status").put("payload", JSONObject().put("activity_code", "working")))
                seen += work.now()
            }.follow(null)
        }
        assertEquals(listOf(true, false), seen.take(2))
    }

    @Test
    fun `the end of the conversation ends it at once`() {
        follow { _, _ -> throw CancellationException("over") }
        assertTrue(waits.isEmpty())
    }
}
