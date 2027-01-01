package io.github.muserooms.phone.calls

import io.github.muserooms.assertRefused
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.FakeCallLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CallEndTest {
    /** What was done to a call and what Muse is told. */
    private fun end(call: Boolean, ringing: Boolean = false, obeys: Boolean = true): Pair<String, String> = runBlocking {
        val did = mutableListOf<String>()
        val line = FakeCallLine(did).also { it.calls = if (call) 1 else 0; it.ringing = ringing; it.onEnd = { if (obeys) it.calls = 0 } }
        val told = runCatching { CallEnd.end(line).getString("result") }.getOrElse { (it as CommandFailure).code }
        did.joinToString() to told
    }

    @Test fun `a call that goes on is ended`() = assertEquals("end phone call" to "ended", end(call = true))
    @Test fun `a ringing one is declined`() = assertEquals("decline" to "declined", end(call = true, ringing = true))
    @Test fun `without a call nothing is done`() = assertEquals("" to "not_found", end(call = false))
    @Test fun `Muse learns when it did not end`() = assertEquals("end phone call" to "failed", end(call = true, obeys = false))

    @Test fun `where no call can be taken Muse is told so`() {
        assertRefused("unavailable") { runBlocking { CallEnd.end(null) } }
    }

    @Test fun `one of two ends and Muse hears of the other`() = runBlocking {
        val line = FakeCallLine().also { it.calls = 2; it.onEnd = { it.calls = 1 } }
        val told = CallEnd.end(line)
        assertEquals("ended", told.getString("result"))
        assertEquals(true, told.has("note"))
    }
}
