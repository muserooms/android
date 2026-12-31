package io.github.muserooms.base

import io.github.muserooms.muse.protocol.SecretSealer
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import javax.crypto.AEADBadTagException

/**
 * A text kept encrypted, as the device's storage is not. [plain] is where an older version kept it in the open:
 * it is read once and goes when the encrypted copy is written. For one thread at a time.
 */
internal class SealedFile(private val file: File, private val plain: File, private val sealer: SecretSealer) {
    /**
     * There is a text that could not be read, but may be the next time: Android Keystore can be busy or slow to start.
     * Until [read] works, [write] refuses, as it would put a new text over it.
     */
    @Volatile var waiting = false
        private set

    /** The text, or null when there is none. Throws when it is there but cannot be read. */
    fun read(): String? {
        if (file.exists()) {
            val text = try {
                sealer.open(file.readBytes()).toString(Charsets.UTF_8)
            } catch (e: Exception) {
                waiting = !spoiled(e)
                throw e
            }
            waiting = false
            plain.delete()
            return text
        }
        if (!plain.exists()) return null
        // Should the encrypted copy fail, the next write tries again; the open one stays until then.
        return plain.readText().also { text -> runCatching { write(text) } }
    }

    /** Whole each time, so that a cut-off write leaves the last good copy. */
    fun write(text: String) {
        if (waiting) throw IOException("the kept text is not read yet")
        val next = File(file.path + ".new")
        FileOutputStream(next).use { out ->
            out.write(sealer.seal(text.toByteArray(Charsets.UTF_8)))
            out.fd.sync()
        }
        if (!next.renameTo(file)) throw IOException("not replaced")
        plain.delete()
    }

    /** False when some of it is still there. */
    fun delete(): Boolean {
        waiting = false
        file.delete()
        plain.delete()
        return !file.exists() && !plain.exists()
    }

    /** It will never open: cut off, changed, or sealed with a key that is gone. */
    private fun spoiled(e: Exception) = e is AEADBadTagException || e is IllegalArgumentException ||
        e is GeneralSecurityException && e.javaClass.simpleName == "KeyPermanentlyInvalidatedException"
}
