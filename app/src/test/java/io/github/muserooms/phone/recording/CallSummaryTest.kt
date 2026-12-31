package io.github.muserooms.phone.recording

import io.github.muserooms.link.ChatFile
import java.time.ZoneOffset
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallSummaryTest {
    @Test
    fun `the recording goes as a file with its words, not as a voice message`() {
        val body = ChatFile.body("Please summarise the call.", "audio/ogg", "phone-call-1-0-93.ogg", byteArrayOf(1, 2, 3), null, "node")
        assertTrue(body.isNull("session_id"))
        val items = body.getJSONArray("items")
        assertEquals("Please summarise the call.", items.getJSONObject(0).getString("text"))
        val file = items.getJSONObject(1)
        assertEquals(listOf("file", "audio/ogg", "phone-call-1-0-93.ogg"), listOf("type", "mime_type", "filename").map(file::getString))
        assertArrayEquals(byteArrayOf(1, 2, 3), Base64.getDecoder().decode(file.getString("data_base64")))
        assertEquals("side", ChatFile.body("", "audio/ogg", "a", ByteArray(1), "side", "node").getString("session_id"))
    }

    @Test
    fun `when the call was`() = assertEquals("2026-12-29 01:50", CallSummary.time(1_798_509_000_000, ZoneOffset.UTC))
}
