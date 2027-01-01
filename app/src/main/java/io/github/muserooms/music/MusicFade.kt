package io.github.muserooms.music

/** The music's volume, going down to nothing, so that it does not stop all of a sudden. */
internal interface MusicFade {
    /** Fades the music out, then runs [stop], which stops the player; [playing] tells when it did. */
    fun out(playing: () -> Boolean, stop: () -> Unit)
    /** No fade may stop the music or keep it down. */
    fun cancel()
}
