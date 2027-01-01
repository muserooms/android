package io.github.muserooms.wake

import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.voice.VoiceEnrollment
import kotlinx.coroutines.flow.StateFlow

/** What the settings ask of the wake word. */
internal interface WakeControls {
    /** Which word wakes Muse. */
    val word: StateFlow<WakeWords.State>
    /** Someone says the wake word for the recordings, led by a card on the screen. */
    val enrollment: VoiceEnrollment
    fun setSensitivity(next: WakeSensitivity)
    /** The word learned from the owner's voice, or "Hey Muse". */
    fun useOwn(own: Boolean)
}
