package io.github.muserooms.audio

import java.util.concurrent.atomic.AtomicLong

/** Each detector reset also invalidates any detection still waiting to start a call. */
internal class WakeCallGuard {
    private val revision = AtomicLong()
    val generation get() = revision.get()
    fun reset() { revision.incrementAndGet() }

    /** Whether a call may start: by a tap (null) always, by the wake word only while its detection still counts. */
    fun accepts(detection: Long?): Boolean = detection == null || detection == generation
}
