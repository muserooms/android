package io.github.muserooms.audio

/**
 * One microphone for two. The wake word has it all day, a phone call borrows it: the device's sound for
 * calls (even loudness, less noise, no echo) stays silent while anyone listens to its sound for speech
 * recognition.
 */
internal class MicLoan {
    /** The call wants it: the wake word must close it. */
    val wanted get() = calls > 0
    /** One call may still be closing the microphone as the next one takes it. */
    @Volatile private var calls = 0
    private var held = false

    /** The wake word is about to open the microphone, unless this is false. */
    @Synchronized
    fun hold(): Boolean {
        if (wanted) return false
        held = true
        return true
    }

    /** The wake word has closed it. */
    @Synchronized
    fun release() {
        held = false
        (this as Object).notifyAll()
    }

    /** For the call. Waits a moment for the wake word to close it; without that the call is better than none. */
    @Synchronized
    fun take(waitMs: Long = 500) {
        calls++
        val until = System.nanoTime() + waitMs * 1_000_000
        while (held) {
            val left = (until - System.nanoTime()) / 1_000_000
            if (left <= 0) return
            (this as Object).wait(left)
        }
    }

    @Synchronized
    fun giveBack() { calls-- }
}
