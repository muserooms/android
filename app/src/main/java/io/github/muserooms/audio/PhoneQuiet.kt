package io.github.muserooms.audio

/**
 * No music while the owner is busy with the phone: the phone's own music is paused, and the Echo Show
 * plays nothing as music, not even the ringtone the iPhone sends over Bluetooth audio.
 *
 * An answered call is a new notification a moment after the ring's one goes, so the music comes back
 * only when the phone has been free for [RELEASE_MS]. Music that the call stopped plays on then.
 */
internal class PhoneQuiet(
    private val speaker: Speaker,
    /** Runs a step after a delay: a Handler on the device, a clock in tests. */
    private val later: (Long, () -> Unit) -> Unit,
) {
    interface Speaker {
        /** Whether the music is muted for the phone, kept over a restart. */
        var muted: Boolean
        /** Stops the phone's music; true when it was playing. */
        fun pauseMusic(): Boolean
        /** Plays it on, unless someone here chose otherwise since [pauseMusic]. */
        fun resumeMusic()
    }

    private var busy = false
    /** The call stopped the music. */
    private var stopped = false
    /** Raised by each change, so a release scheduled before it does nothing. */
    private var change = 0

    /** The app started: a restart during a call must not leave the music muted. */
    fun recover() {
        if (speaker.muted) speaker.muted = false
    }

    fun follow(busyNow: Boolean) {
        if (busyNow == busy) return
        busy = busyNow
        val mine = ++change
        if (!busyNow) {
            later(RELEASE_MS) { if (mine == change) release() }
        } else if (!speaker.muted) {
            stopped = speaker.pauseMusic()
            speaker.muted = true
        }
    }

    private fun release() {
        speaker.muted = false
        if (stopped) speaker.resumeMusic()
        stopped = false
    }

    companion object {
        const val RELEASE_MS = 2_000L
    }
}
