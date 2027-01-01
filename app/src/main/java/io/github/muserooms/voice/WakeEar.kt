package io.github.muserooms.voice

import io.github.muserooms.muse.wakeword.WakeDetector
import io.github.muserooms.muse.wakeword.WakeWordDetector
import java.io.Closeable

/** What listens for the wake word all day: "Hey Muse" from anyone, or the owner's own word from the owner. */
internal interface WakeEar : WakeDetector, Closeable {
    /** The best score since the last time this was asked, 0 to 1. */
    fun takePeakScore(): Float
}

internal class HeyMuseEar(private val detector: WakeWordDetector) : WakeEar, WakeDetector by detector {
    override fun takePeakScore() = detector.takePeakScore()
    override fun close() = detector.close()
}

/** In place of the owner's own word while it cannot be read: hears nothing, so the microphone stays in use for conversations. */
internal object DeafEar : WakeEar {
    override fun reset() = Unit
    override fun feed(pcm24k: ShortArray, frames: Int) = false
    override fun takePeakScore() = 0f
    override fun close() = Unit
}
