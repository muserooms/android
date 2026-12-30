package io.github.muserooms.music

import android.os.SystemClock
import io.github.muserooms.talk.QuickIntent

/**
 * "Hey Muse, next song": the music controls among the quick actions ([QuickIntent] reads the
 * words). Muse hears the same words and may send the command too; [museMayRun] keeps it from
 * running twice.
 */
internal object QuickMusic {
    /** The music command [text] asks for on its own (次の曲, 音楽ちょっと止めて, stop the music), or null. */
    fun match(text: String): String? =
        QuickIntent.parse(text, emptyList(), emptyMap())?.act?.command?.takeIf { it.startsWith("media.") }

    private val lock = Any()
    private var ranAt = 0L
    private var ranName: String? = null
    private var museAt = 0L
    private var museName: String? = null

    /**
     * Called before Muse's music command [name] runs. False when the device just ran the
     * same kind of change for the user's words, so Muse's copy is answered without acting.
     */
    fun museMayRun(name: String, now: Long = SystemClock.elapsedRealtime()): Boolean = synchronized(lock) {
        if (name == "media.now_playing" || name == "media.queue" || name == "media.show_queue") return true
        if (ranName != null && now - ranAt < GUARD_MS) return false
        museAt = now
        museName = name
        true
    }

    /**
     * Called when the user's words matched [name]. False when Muse already ran it in this
     * call (since [callStartedAt]), so the device does not run it a second time.
     */
    fun deviceMayRun(name: String, callStartedAt: Long, now: Long = SystemClock.elapsedRealtime()): Boolean = synchronized(lock) {
        ranAt = now
        ranName = name
        !(museName == name && museAt >= callStartedAt)
    }

    internal fun resetForTest() = synchronized(lock) {
        ranAt = 0L; ranName = null; museAt = 0L; museName = null
    }

    /** How long after the device ran a command Muse's own music commands are ignored. */
    const val GUARD_MS = 6_000L
}
