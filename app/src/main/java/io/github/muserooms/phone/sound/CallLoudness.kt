package io.github.muserooms.phone.sound

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import io.github.muserooms.audio.CallVolume

/**
 * How loud the caller is: a call starts as loud as Muse's voice, and the keys move it by the music's small steps. Android's Bluetooth sets the call volume
 * to what the phone last had, at the ring and again just after the answer, often close to nothing.
 */
internal class CallLoudness(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val settle = Runnable { CallVolume.syncVoice(context) }

    /** From 0 to 1. */
    val level: Float
        get() {
            return (CallVolume.callLevel ?: CallVolume.musicIndex(audio)).toFloat() / CallVolume.top(audio)
        }

    fun begin() {
        if (CallVolume.callLevel == null) CallVolume.callLevel = CallVolume.musicIndex(audio)
        settle.run()
        main.postDelayed(settle, AFTER_PHONE_MS)
    }

    /** A volume key. */
    fun step(up: Boolean) {
        val now = CallVolume.callLevel ?: return
        CallVolume.callLevel = (now + if (up) 1 else -1).coerceIn(1, CallVolume.top(audio))
        settle.run()
    }

    /** The call is over, answered or not: the volume is Muse's again. */
    fun end() {
        main.removeCallbacks(settle)
        CallVolume.callLevel = null
        settle.run()
    }

    private companion object {
        /** The phone's own volume came 0.3 s after the answer. */
        const val AFTER_PHONE_MS = 1_000L
    }
}
