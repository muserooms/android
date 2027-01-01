package io.github.muserooms.music

import io.github.muserooms.audio.CallVolume

/** The [MusicFade] of the device's own music [volume]. */
internal class PlayerFade(private val volume: CallVolume) : MusicFade {
    override fun out(playing: () -> Boolean, stop: () -> Unit) = volume.fadeOut(playing, stop)
    override fun cancel() = volume.cancelFade()
}
