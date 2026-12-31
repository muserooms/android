package io.github.muserooms.link

import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.NoiseHeader
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Base64
import java.util.UUID

/** A message with a file for Muse's chat, as if the owner had attached it there. Not for the main thread. */
internal object ChatFile {
    private const val MOST_BYTES = 2 * 1024 * 1024

    /** Throws [IOException] when the chat does not take it. */
    suspend fun send(session: LinkSession, chat: String?, text: String, mime: String, name: String, bytes: ByteArray) {
        val (status, _) = session.request("POST", "/chat/stream", body(text, mime, name, bytes, chat, session.device.nodeId).toString().toByteArray(), listOf(
            NoiseHeader("x-request-id", UUID.randomUUID().toString()), NoiseHeader("x-app-id", "musegadget"),
            NoiseHeader("Content-Type", "application/json")))
        if (status !in 200..299) throw IOException("The chat did not take the recording (HTTP $status).")
    }

    internal fun body(text: String, mime: String, name: String, bytes: ByteArray, chat: String?, device: String?): JSONObject {
        if (bytes.size > MOST_BYTES) throw CommandFailure("failed", "The recording is too large to send.")
        return JSONObject().put("message", text).put("device_id", device).put("session_id", chat ?: JSONObject.NULL).put("output_modality", "text")
            .put("items", JSONArray().put(JSONObject().put("type", "text").put("text", text))
                .put(JSONObject().put("type", "file").put("mime_type", mime).put("filename", name)
                    .put("data_base64", Base64.getEncoder().encodeToString(bytes))))
    }
}
