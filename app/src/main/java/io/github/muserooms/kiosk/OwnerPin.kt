package io.github.muserooms.kiosk

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The owner's PIN for the settings. Only a salted PBKDF2 hash is kept. After [FREE_TRIES] wrong
 * PINs in a row each further try waits, starting at 30 s and doubling up to 15 minutes; the count
 * and the wait survive a restart. ADB can clear the PIN (AdminCommandReceiver ACTION_RESET_PIN).
 */
internal class OwnerPin(private val store: Store, private val now: () -> Long = System::currentTimeMillis) {
    interface Store {
        fun string(key: String): String?
        fun long(key: String): Long
        fun put(key: String, value: String?)
        fun put(key: String, value: Long)
    }

    sealed class Result {
        data object Ok : Result()
        data object Wrong : Result()
        data class Wait(val ms: Long) : Result()
    }

    val isSet: Boolean get() = store.string(KEY_HASH) != null

    fun set(pin: String) {
        require(isValid(pin)) { "A PIN is 4 to 8 digits" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val enc = Base64.getEncoder()
        store.put(KEY_HASH, "v1:$ITERATIONS:${enc.encodeToString(salt)}:${enc.encodeToString(hash(pin, salt, ITERATIONS))}")
        resetTries()
    }

    fun clear() {
        store.put(KEY_HASH, null)
        resetTries()
    }

    /**
     * How long the next try must wait, in ms; 0 when it may try now. Never more than [MAX_WAIT_MS]: when the
     * clock was set back after the wrong tries, the wait begins anew, at the time it is now.
     */
    fun waitMs(): Long {
        val left = store.long(KEY_UNTIL) - now()
        if (left > MAX_WAIT_MS) store.put(KEY_UNTIL, now() + MAX_WAIT_MS)
        return left.coerceIn(0, MAX_WAIT_MS)
    }

    fun check(pin: String): Result {
        val wait = waitMs()
        if (wait > 0) return Result.Wait(wait)
        val saved = store.string(KEY_HASH)?.split(':') ?: return Result.Wrong
        val ok = saved.size == 4 && saved[0] == "v1" && runCatching {
            val dec = Base64.getDecoder()
            MessageDigest.isEqual(dec.decode(saved[3]), hash(pin, dec.decode(saved[2]), saved[1].toInt()))
        }.getOrDefault(false)
        if (ok) {
            resetTries()
            return Result.Ok
        }
        val failures = store.long(KEY_FAILURES) + 1
        store.put(KEY_FAILURES, failures)
        if (failures >= FREE_TRIES) {
            val ms = minOf(MAX_WAIT_MS, FIRST_WAIT_MS shl (failures - FREE_TRIES).toInt().coerceAtMost(10))
            store.put(KEY_UNTIL, now() + ms)
            return Result.Wait(ms)
        }
        return Result.Wrong
    }

    private fun resetTries() {
        store.put(KEY_FAILURES, 0L)
        store.put(KEY_UNTIL, 0L)
    }

    companion object {
        const val FREE_TRIES = 5
        const val FIRST_WAIT_MS = 30_000L
        const val MAX_WAIT_MS = 15 * 60_000L
        // This 32-bit device takes well under a second for this; a PIN has few values, so the wait
        // between tries does most of the work.
        private const val ITERATIONS = 20_000
        private const val KEY_HASH = "pin"
        private const val KEY_FAILURES = "pin_failures"
        private const val KEY_UNTIL = "pin_wait_until"
        private const val PREFS = "owner"

        fun isValid(pin: String) = pin.length in 4..8 && pin.all { it in '0'..'9' }

        private fun hash(pin: String, salt: ByteArray, iterations: Int): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, 256)).encoded

        fun of(context: Context): OwnerPin {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return OwnerPin(object : Store {
                override fun string(key: String) = prefs.getString(key, null)
                override fun long(key: String) = prefs.getLong(key, 0L)
                override fun put(key: String, value: String?) { prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.commit() }
                override fun put(key: String, value: Long) { prefs.edit().putLong(key, value).commit() }
            })
        }
    }
}
