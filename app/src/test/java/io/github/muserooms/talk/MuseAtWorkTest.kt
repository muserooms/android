package io.github.muserooms.talk

import io.github.muserooms.muse.protocol.CallSilenceTimer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuseAtWorkTest {
    private var now = 1_000L

    private fun status(code: Any?, thread: Boolean? = false, name: String = "agent.status") = JSONObject().put("event", name)
        .put("payload", JSONObject().put("activity_code", code).apply { if (thread != null) put("is_thread", thread) })

    private fun work(thread: String? = null, vararg events: JSONObject) = MuseAtWork(thread) { now }.apply { events.forEach(::feed) }

    @Test
    fun `Muse works from its first word of it until it is back`() {
        assertFalse(work().now())
        assertTrue(work(null, status("working")).now())
        assertTrue("one the app does not know yet", work(null, status("painting_something")).now())
        for (rest in listOf("online", "idle", "", "out_of_credits", "failed")) assertFalse(rest, work(null, status("working"), status(rest)).now())
    }

    @Test
    fun `other news says nothing about it`() {
        assertTrue(work(null, status("working"), status("online", name = "task.status"), status(null), JSONObject().put("event", "agent.status")).now())
    }

    @Test
    fun `only the chat of the conversation counts`() {
        assertFalse(work(null, status("working", thread = true)).now())
        assertFalse(work("side", status("working", thread = false)).now())
        assertTrue(work("side", status("working", thread = true)).now())
        assertTrue(work("side", status("working", thread = null)).now())
    }

    @Test
    fun `a lost end does not keep the conversation open for ever`() {
        val work = work(null, status("working"))
        now += MuseAtWork.MOST_MS - 1
        assertTrue(work.now())
        now += 1
        assertFalse(work.now())
        work.feed(status("working"))
        work.unknown()
        assertFalse(work.now())
    }

    /** The silence starts anew when the picture is there, so the owner has the whole time to say something about it. */
    @Test
    fun `the silence counts only from when the work is done`() {
        val work = work(null, status("working"))
        val timer = CallSilenceTimer(7_000, 15_000, 30_000) {}
        var ended: Long? = null
        var second = 0L
        runCatching {
            runBlocking {
                work.hold(timer) {
                    if (++second == 60L) work.feed(status("online"))
                    if (timer.expired(busy = false, nowMs = second * 1_000)) { ended = second; throw CancellationException() }
                }
            }
        }
        assertEquals(75L, ended)
    }
}
