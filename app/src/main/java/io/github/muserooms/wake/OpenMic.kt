package io.github.muserooms.wake

import android.util.Log
import io.github.muserooms.device.MicTuning
import io.github.muserooms.muse.audio.AndroidMic24kCapture
import java.io.Closeable

/** The microphone while it is open: 24 kHz mono, 16 bits, 40 ms at a time. */
internal interface OpenMic : Closeable {
    suspend fun nextFrame(): ByteArray
}

/** Opens the microphone in the way that suits this model. */
internal class MicOpener(private val tuning: MicTuning) {
    private var captureRate: Int? = null

    fun open(): OpenMic {
        tuning.stereo?.let { stereo ->
            try {
                return StereoMic(stereo)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Microphone not opened in stereo, trying the usual way: ${e.message}")
            }
        }
        return UsualMic(AndroidMic24kCapture(deviceRate = deviceRate()))
    }

    private fun deviceRate(): Int = captureRate ?: AndroidMic24kCapture.captureRateFor(AndroidMic24kCapture.nativeInputRate()).also {
        // Open the microphone at the rate it really runs at, so Android does not resample
        // it by linear interpolation, which costs the wake word detector part of its score.
        captureRate = it
        Log.i(TAG, "Microphone opened at $it Hz")
    }

    private class UsualMic(private val capture: AndroidMic24kCapture) : OpenMic, Closeable by capture {
        override suspend fun nextFrame() = capture.nextFrame()
    }

    private companion object { const val TAG = "MuseRooms" }
}
