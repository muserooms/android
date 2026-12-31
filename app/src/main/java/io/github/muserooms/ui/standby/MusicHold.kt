package io.github.muserooms.ui.standby

/**
 * Keeps the music card away while the phone is busy with a call, and after it until music starts
 * again: what "plays" just then is the ringtone, not the owner's music. [clock] is in ms.
 */
internal class MusicHold(private val clock: () -> Long) {
    private var holding = false
    /** When the phone was free again, or null while it is busy. */
    private var freeAt: Long? = null
    private var playing = false

    /** What still plays [SETTLED_MS] after the call is the owner's music, also when its start was missed. */
    val held: Boolean get() = holding && !(playing && freeAt.let { it != null && clock() - it >= SETTLED_MS })

    /** True when the phone just became free: look at [held] again after [SETTLED_MS]. */
    fun follow(phoneBusy: Boolean): Boolean {
        if (phoneBusy) {
            holding = true
            freeAt = null
        } else if (holding && freeAt == null) {
            freeAt = clock()
            return true
        }
        return false
    }

    /** Music that starts a moment after the call is the owner's once more. */
    fun onMusic(playingNow: Boolean) {
        val started = playingNow && !playing
        playing = playingNow
        val free = freeAt ?: return
        if (started && clock() - free > GRACE_MS) holding = false
    }

    /** The owner asked for the music: no ringtone. */
    fun release() {
        if (freeAt != null) holding = false
    }

    companion object {
        /** The ringtone's stream can stop and start again just after the ring; music after this is the owner's. */
        const val GRACE_MS = 3_000L
        /** Longer than the phone's stale "playing" stays believed after a ring (MusicStream). */
        const val SETTLED_MS = 6_000L
    }
}
