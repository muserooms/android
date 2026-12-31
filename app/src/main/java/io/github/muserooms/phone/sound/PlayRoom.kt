package io.github.muserooms.phone.sound

/**
 * How much of the caller's sound may wait at the speaker, in frames. All of it is delay, so it starts
 * at two of the speaker's own steps and grows by one each time the sound broke off. The speaker is
 * uneven while it starts: breaks in the first [settle] blocks say nothing about the rest of the call.
 */
internal class PlayRoom(private val step: Int, private val most: Int, private val settle: Int = 60) {
    var frames = minOf(2 * step, most)
        private set
    private var breaks = 0
    private var blocks = 0

    /** Before each block, with the [count] of breaks since the start. Returns whether the sound broke off since the last. */
    fun follow(count: Int): Boolean {
        blocks++
        if (count <= breaks) return false
        breaks = count
        if (blocks > settle) frames = minOf(frames + step, most)
        return true
    }
}
