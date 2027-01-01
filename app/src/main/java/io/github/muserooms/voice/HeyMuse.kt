package io.github.muserooms.voice

import android.util.Log
import io.github.muserooms.base.becomes
import io.github.muserooms.muse.wakeword.WakeSensitivity
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * "Hey Muse" from anyone. Meta's model, which is in the SDK, learned it from English voices only. While the device is in
 * Japanese, a model that learned the Japanese way to say it too is used instead (docs/third-party-notices.md).
 */
internal class HeyMuse(
    /** Where the app keeps the model: the detector reads it from a file, not from the app's package. */
    private val folder: File,
    private val language: () -> String?,
    private val bundled: () -> ByteArray,
    /** Opens a detector with a model, or with Meta's for null. */
    private val detector: (WakeSensitivity, File?) -> WakeEar,
) {
    private var openedFor: Boolean? = null
    private val japanese get() = language() == "ja"

    /** Whether the language changed since [open], so that the other model is the right one now. */
    val outdated: Boolean @Synchronized get() = openedFor.let { it != null && it != japanese }

    /** Throws when not even Meta's model runs. */
    @Synchronized
    fun open(sensitivity: WakeSensitivity): WakeEar {
        openedFor = japanese
        if (japanese) {
            try {
                return detector(sensitivity, model())
            } catch (e: IOException) {
                Log.w(TAG, "the Japanese model is not there, Meta's is used: ${e.message}")
            } catch (e: IllegalStateException) {
                Log.w(TAG, "the Japanese model does not run, Meta's is used: ${e.message}")
            }
        }
        return detector(sensitivity, null)
    }

    /** Written anew unless it is whole: also after an update that brings another one. */
    private fun model(): File {
        val file = File(folder, FILE)
        if (file.exists() && sha256(file.readBytes()) == SHA256) return file
        val bytes = bundled()
        if (sha256(bytes) != SHA256) throw IOException("not the expected model")
        val part = File(folder, "$FILE.new")
        part.writeBytes(bytes)
        if (!part.becomes(file)) throw IOException("not saved")
        return file
    }

    companion object {
        private const val TAG = "MuseRoomsVoice"
        const val FILE = "hey_muse_ja_en.pte"
        const val SHA256 = "320260434dc3bc2364d201f4c12743218b751bd99d451dbdd8aafdd1e5d1ebe8"

        private fun sha256(bytes: ByteArray) =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
