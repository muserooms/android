package io.github.muserooms.phone

import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import android.os.SystemClock

/** Phone calls with made-up people, for screenshots; nobody is called. */
internal object CallSamples {
    private const val TALKED_MS = 83_000L

    /** The face for a preview [mode], or null when it is not one of these. */
    fun face(mode: String, samples: PreviewSamples): CallFace? {
        val caller = PhoneCaller(samples.people.first(), number = samples.number(1))
        return when (mode) {
            "phone_ringing" -> CallFace.Ringing(caller, canAnswer = true)
            "phone_calling" -> CallFace.Calling(caller)
            "phone_talking" -> CallFace.Talking(caller, SystemClock.elapsedRealtime() - TALKED_MS, muted = false)
            else -> null
        }
    }
}
