package io.github.muserooms.wake

import io.github.muserooms.muse.wakeword.WakeSensitivity

/** What the settings ask of the wake word. */
internal interface WakeControls {
    fun setSensitivity(next: WakeSensitivity)
    /** The word learned from the owner's voice, or "Hey Muse". */
    fun useOwn(own: Boolean)
}
