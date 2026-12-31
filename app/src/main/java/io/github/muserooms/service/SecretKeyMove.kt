package io.github.muserooms.service

import android.util.Log
import io.github.muserooms.base.becomes
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.muse.protocol.SecretSealer
import java.io.File
import java.security.KeyStore
import java.util.Base64

/**
 * Moves the sealed secrets (the SDK token and the pairing) from the key the app used before it was
 * renamed to the key it uses now, then deletes the old key. Runs before the store opens them; does
 * nothing when the old key is not there.
 */
internal object SecretKeyMove {
    const val ALIAS = "muserooms-secrets"
    /** The key's name before the app was renamed. */
    const val LEGACY_ALIAS = "echomuse-secrets"

    /** The files [io.github.muserooms.muse.protocol.GadgetStateStore] seals, and the mark it puts on them. */
    internal val SEALED_FILES = listOf("sdk_token", "pairing.json")
    internal const val SEALED_PREFIX = "muse-sealed:v1:"

    private const val TAG = "MuseRooms"

    fun run(dir: File) {
        if (!keystoreHas(LEGACY_ALIAS)) return
        val moved = move(dir, AndroidKeystoreSealer(LEGACY_ALIAS), AndroidKeystoreSealer(ALIAS))
        Log.i(TAG, "Secret key move: ${if (moved) "done" else "kept the old key"}")
        if (moved) runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(LEGACY_ALIAS) }
    }

    /**
     * Seals each secret in [dir] again with [to]. A secret [to] already opens stays as it is. True
     * when every secret now opens with [to], so [from] is no longer needed; false keeps [from] (a
     * secret it could not open, or a write that failed), and the next start tries again.
     */
    internal fun move(dir: File, from: SecretSealer, to: SecretSealer): Boolean {
        var allMoved = true
        for (name in SEALED_FILES) {
            val file = File(dir, name)
            if (!file.isFile) continue
            val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrElse { allMoved = false; continue }
            if (!raw.startsWith(SEALED_PREFIX)) continue
            val sealed = runCatching { Base64.getDecoder().decode(raw.substring(SEALED_PREFIX.length).trim()) }.getOrNull() ?: continue
            if (runCatching { to.open(sealed) }.isSuccess) continue
            val plain = runCatching { from.open(sealed) }.getOrElse {
                // Neither key opens it: it is unreadable either way, and the store treats it as gone.
                if (SecretSealer.cannotOpen(it)) continue
                allMoved = false
                continue
            }
            val ok = runCatching {
                val tmp = File(dir, ".$name.move.tmp")
                tmp.writeText(SEALED_PREFIX + Base64.getEncoder().encodeToString(to.seal(plain)), Charsets.UTF_8)
                if (!tmp.becomes(file)) { tmp.delete(); error("rename failed") }
            }.isSuccess
            if (!ok) allMoved = false
        }
        return allMoved
    }

    private fun keystoreHas(alias: String): Boolean =
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias) }.getOrDefault(false)
}
