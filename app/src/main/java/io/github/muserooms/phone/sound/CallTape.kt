package io.github.muserooms.phone.sound

import java.io.Closeable

/** Records a phone call: what each side sends, in blocks at [CallSound.RATE]. Never waits. */
internal interface CallTape : Closeable {
    /** Our side as the caller hears it. */
    fun room(samples: ShortArray)
    fun caller(samples: ShortArray)
    /** It could not write; another one has to go on. */
    val broken: Boolean
}

/**
 * Puts the two sides of a call into one sound. The microphone sets the pace; the caller's blocks have
 * another size and clock, so they wait here for their moment.
 */
internal class TapeMix {
    private val caller = ArrayDeque<Short>()

    @Synchronized
    fun caller(samples: ShortArray) {
        samples.forEach(caller::addLast)
        while (caller.size > MOST_WAITING) caller.removeFirst()
    }

    @Synchronized
    fun room(samples: ShortArray) = ShortArray(samples.size) { i ->
        (samples[i] + (caller.removeFirstOrNull() ?: 0)).coerceIn(-32768, 32767).toShort()
    }

    companion object {
        /** 0.3 s: more only means that the clocks drifted apart. */
        const val MOST_WAITING = CallSound.RATE * 3 / 10
    }
}
