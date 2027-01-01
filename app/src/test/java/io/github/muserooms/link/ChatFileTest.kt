package io.github.muserooms.link

import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A recording of a call on its way to Muse's chat, over the real protocol. */
class ChatFileTest {
    private val call = ByteArray(700_000) { (it * 7).toByte() }

    /** Larger than what the SDK puts into one frame: it goes in many parts. */
    @Test fun aLongRecordingArrivesWhole() = FakeMuse { FakeMuse.Reply(200, "{}") }.use { muse ->
        runBlocking { ChatFile.send(muse.session, "side", "Please summarise the call.", "audio/ogg", "phone-call-1.ogg", call) }
        val asked = muse.asked.single()
        assertEquals("POST" to "/chat/stream", asked.method to asked.path)
        assertEquals("application/json", asked.headers["content-type"])
        val sent = JSONObject(asked.text)
        assertEquals("side", sent.getString("session_id"))
        val file = sent.getJSONArray("items").getJSONObject(1)
        assertEquals("phone-call-1.ogg", file.getString("filename"))
        assertArrayEquals(call, Base64.getDecoder().decode(file.getString("data_base64")))
        assertTrue("not taken for the owner's words", ChatFile.sentHere("Please summarise the call."))
    }

    @Test fun oneTheChatDoesNotTakeIsToldOf() = FakeMuse { FakeMuse.Reply(413, "") }.use { muse ->
        val e = runCatching { runBlocking { ChatFile.send(muse.session, null, "x", "audio/ogg", "a.ogg", ByteArray(3)) } }.exceptionOrNull()
        assertTrue("$e", e is IOException && "413" in e.message!!)
    }
}
