package io.github.muserooms.talk.quick

import android.os.SystemClock

/**
 * "Hey Muse, next song": the device runs it for the owner's own words, and Muse, who hears the same words, may send the
 * command too. This keeps it from running twice.
 */
internal class MusicOnce(private val elapsedMs: () -> Long = SystemClock::elapsedRealtime) {
    private var ranAt = 0L
    private var ranName: String? = null
    private var museAt = 0L
    private var museName: String? = null

    /**
     * Called before Muse's music command [name] runs. False when the device just ran the
     * same kind of change for the user's words, so Muse's copy is answered without acting.
     */
    @Synchronized
    fun museMayRun(name: String): Boolean {
        if (name == "media.now_playing" || name == "media.queue" || name == "media.show_queue") return true
        val now = elapsedMs()
        if (ranName != null && now - ranAt < GUARD_MS) return false
        museAt = now
        museName = name
        return true
    }

    /**
     * Called when the user's words matched [name]. False when Muse already ran it in this
     * call (since [callStartedAt]), so the device does not run it a second time.
     */
    @Synchronized
    fun deviceMayRun(name: String, callStartedAt: Long): Boolean {
        ranAt = elapsedMs()
        ranName = name
        return !(museName == name && museAt >= callStartedAt)
    }

    companion object {
        /** How long after the device ran a command Muse's own music commands are ignored. */
        const val GUARD_MS = 6_000L
    }
}
