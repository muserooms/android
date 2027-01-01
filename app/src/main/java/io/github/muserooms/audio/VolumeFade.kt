package io.github.muserooms.audio

/**
 * Stops the music without cutting it off: the volume goes down quickly, the player is told to stop, and
 * the volume comes back once nothing plays any more. Meanwhile [level] is the music's own level, for
 * everyone else who reads or changes it. [out], [finish] and [cancel] come from one thread.
 */
internal class VolumeFade(
    private val read: () -> Int,
    private val write: (Int) -> Unit,
    /** Runs a step after a delay: a Handler on the device, a clock in tests. */
    private val later: (Long, () -> Unit) -> Unit,
) {
    /** The level the music comes back to, while it is faded; else null. */
    @Volatile var level: Int? = null
    private var stop: (() -> Unit)? = null
    /** Raised by each start and end, so a step scheduled before it does nothing. */
    private var turn = 0

    /** Fades the music out, then runs [stop]. [playing]: whether the player still says that it plays. */
    fun out(playing: () -> Boolean, stop: () -> Unit) {
        if (level != null) return
        val from = read()
        // Silent already: nothing to fade.
        if (from <= 0) return stop()
        level = from
        this.stop = stop
        turn++
        down(from - 1, FADE_MS / from, playing)
    }

    /** At once: the player stops and the level is back, as before the phone's ring. */
    fun finish() {
        tellPlayer()
        back()
    }

    /** The music is wanted after all: the level is back, and the player is not stopped if it was not yet. */
    fun cancel() {
        stop = null
        back()
    }

    private fun down(to: Int, stepMs: Long, playing: () -> Boolean) {
        write(to)
        after(stepMs) {
            if (to > 0) down(to - 1, stepMs, playing) else {
                tellPlayer()
                await(playing, WAIT_MS / POLL_MS)
            }
        }
    }

    /** The end of the track is still on its way after the player stops. A player that plays on gets its level back too. */
    private fun await(playing: () -> Boolean, tries: Long) {
        if (playing() && tries > 0) after(POLL_MS) { await(playing, tries - 1) } else after(TAIL_MS, ::back)
    }

    private fun tellPlayer() {
        val run = stop
        stop = null
        run?.invoke()
    }

    private fun back() {
        val to = level ?: return
        turn++
        level = null
        write(to)
    }

    private fun after(ms: Long, step: () -> Unit) {
        val mine = turn
        later(ms) { if (mine == turn) step() }
    }

    companion object {
        const val FADE_MS = 400L
        const val POLL_MS = 100L
        const val WAIT_MS = 2_000L
        const val TAIL_MS = 500L
    }
}
