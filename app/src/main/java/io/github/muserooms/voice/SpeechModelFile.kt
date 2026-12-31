package io.github.muserooms.voice

import io.github.muserooms.base.becomes
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Google's speech_embedding model, kept beside the app and not in it: only who uses a wake word of their own needs it.
 * It is fetched once, and used only when it is exactly the expected file.
 */
internal class SpeechModelFile(
    private val file: File,
    private val sha256: String = SHA256,
    private val fetch: (url: String, max: Int) -> ByteArray,
) {
    /** The model, or null when it is not here or was changed. */
    fun read(): ByteArray? = runCatching { file.readBytes() }.getOrNull()?.takeIf(::expected)

    /** Fetches it unless it is here. Throws [IOException] when that fails; nothing is kept then. */
    fun ensure() {
        if (read() != null) return
        val bytes = fetch(URL, MAX_BYTES)
        if (!expected(bytes)) throw IOException("the speech model is not the expected file")
        val part = File(file.path + ".new")
        part.writeBytes(bytes)
        if (!part.becomes(file)) throw IOException("the speech model was not saved")
    }

    fun delete() { file.delete() }

    private fun expected(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } == sha256

    companion object {
        /** Under the app's files. */
        const val NAME = "speech-embedding.tflite"
        private const val URL = "https://github.com/dscripka/openWakeWord/releases/download/v0.5.1/embedding_model.tflite"
        private const val SHA256 = "c0aea21eb84a4ce90a08c870da41b7a7173b45269e6a3207c71d67c40f3a59d8"
        private const val MAX_BYTES = 2 * 1024 * 1024
    }
}
