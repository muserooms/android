package io.github.muserooms.wake

import android.util.Log
import io.github.muserooms.audio.MicLoan
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.muse.audio.AndroidMic24kCapture
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.voice.DeafEar
import io.github.muserooms.voice.WakeEar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Holds the microphone while nothing else needs it, and opens it anew after a failure. What is heard goes to [Hearing]. */
internal class AudioCaptureLoop(
    /** A phone call on this device borrows the microphone. */
    private val loan: MicLoan,
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val preRollBuffer: PreRollFrameBuffer,
    private val wakeCalls: WakeCallGuard,
    private val room: Hearing.Room,
) {
    private var audioLoopJob: Job? = null
    @Volatile private var captureRate: Int? = null

    private companion object {
        const val TAG = "MuseRooms"
    }

    /** In turn with [ensureAudioLoop], which comes from other threads: only one loop may hold the microphone. */
    @Synchronized
    fun restartAudioLoop() {
        val prev = audioLoopJob
        audioLoopJob = null
        ensureAudioLoop(waitForPrevious = prev)
    }

    @Synchronized
    fun ensureAudioLoop(waitForPrevious: Job? = null) {
        if (audioLoopJob?.isActive == true) return
        audioLoopJob = scope.launch {
            if (waitForPrevious != null) {
                try {
                    waitForPrevious.cancelAndJoin()
                } catch (_: Exception) {
                }
            }
            while (isActive) {
                if (!_state.value.hasMicPermission) {
                    _state.update { it.copy(wakeListeningActive = false) }
                    delay(2000L)
                    continue
                }
                if (!loan.hold()) {
                    delay(100L)
                    continue
                }
                listenOnce()
            }
        }
    }

    /** Opens the microphone and hears it until it is given away, comes back from another app, or fails. */
    private suspend fun CoroutineScope.listenOnce() {
        var record: AndroidMic24kCapture? = null
        var detector: WakeEar? = null
        var failed = false
        try {
            val sensitivity = _state.value.wakeSensitivity
            detector = WakeWords.openOrDeaf(sensitivity)
            val deaf = detector === DeafEar
            val rate = deviceRate()
            record = AndroidMic24kCapture(deviceRate = rate)
            val hearing = Hearing(detector, sensitivity, deaf, _state, preRollBuffer, wakeCalls, room)

            // Deaf only until the owner's word can be read: then this opens anew.
            room.micCameBack() // It is being opened now anyway.
            while (isActive && _state.value.hasMicPermission && !loan.wanted && !(deaf && !WakeWords.state.value.unreadable)) {
                val generation = wakeCalls.generation
                val pcmBytes = record.nextFrame()
                if (!hearing.hear(pcmBytes, generation)) break
            }
            if (loan.wanted) {
                Log.i(TAG, "Wake word off: phone_call, the call has the microphone")
                CallDiagnostics.note("wake phone_call")
                _state.update { it.copy(wakeListeningActive = false) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Audio capture loop restarting after error: ${e.message}")
            _state.update { it.copy(wakeListeningActive = false) }
            failed = true
        } finally {
            try {
                record?.close()
            } catch (_: Exception) {
            }
            loan.release()
            try {
                detector?.close()
            } catch (_: Exception) {
            }
        }
        // Only now, with the microphone given back: a phone call may want it.
        if (failed) delay(1_500L)
    }

    private fun deviceRate(): Int = captureRate ?: AndroidMic24kCapture.captureRateFor(AndroidMic24kCapture.nativeInputRate()).also {
        // Open the microphone at the rate it really runs at, so Android does not resample
        // it by linear interpolation, which costs the wake word detector part of its score.
        captureRate = it
        Log.i(TAG, "Microphone opened at $it Hz")
    }
}
