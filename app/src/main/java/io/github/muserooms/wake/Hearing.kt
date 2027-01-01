package io.github.muserooms.wake

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.BuildConfig
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.muse.protocol.VoiceCall
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.muse.wakeword.WakeWordBacklogException
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.voice.WakeEar
import io.github.muserooms.voice.WakeOpening
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What is heard from one opening of the microphone, frame by frame: for a conversation, or for the word that starts one. */
internal class Hearing(
    private val detector: WakeEar,
    private val sensitivity: WakeSensitivity,
    /** The owner's own word cannot be read now, so [detector] hears nothing. */
    private val deaf: Boolean,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val preRollBuffer: PreRollFrameBuffer,
    private val wakeCalls: WakeCallGuard,
    private val room: Room,
    private val switch: Switch = MicGate,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    /** What it needs of the app, and tells it. */
    interface Room {
        val callActive: Boolean
        /** Which word wakes Muse now. */
        val word: WakeWords.State
        /** Why the service keeps the wake word off right now (a call still closing, an unconfirmed end), or null. */
        val block: String?
        /** Whether another app has the microphone, see [MicSharing]. */
        fun micTaken(): Boolean
        /** Another app or the device has just given the microphone back, see [MicSharing.cameBack]. */
        fun micCameBack(): Boolean
        /** The wake word was said, at this [WakeCallGuard.generation]. */
        fun woke(generation: Long)
        /** Only the wake word was said: the place for the start sound. */
        fun wokeAlone()
        /** Each frame handed to a call, so the call input can read it at once. */
        fun frameForCall()
        /** The call is too far behind to take more. */
        fun overflow()
        /** Each frame while no call is on; null while the microphone is off. */
        fun heard(pcm: ByteArray?)
        /** Tries to read the owner's wake word again. */
        fun repairWord()
    }

    /** The switch that cuts the microphone. */
    interface Switch {
        /** Whether there is one at all. */
        val present: Boolean
        /** True when muted, false when not, null when it cannot be read. */
        fun muted(now: Long): Boolean?
    }

    private val frameShorts = ShortArray(VoiceCall.FRAME_SAMPLES)
    private val silence = MicSilence(room::micTaken, switch.present)
    private var micLogAt = 0L
    private var detectorGeneration = wakeCalls.generation
    private var lastBlock: String? = "starting"
    private var scoreAt = 0L
    private var nearMiss = 0f
    private val recent = ArrayDeque<ByteArray>()
    private var opening: WakeOpening? = null
    private var repairAt = clock() + FIRST_REPAIR_MS

    /** One frame, with the [WakeCallGuard.generation] from before it was read. False when the microphone is to be opened anew. */
    fun hear(pcmBytes: ByteArray, generation: Long): Boolean {
        val nowElapsed = clock()
        repairWhenDue(nowElapsed)
        val wasSilent = silence.muted
        silence.hear(pcmBytes)
        val silent = silence.muted
        val gate = switch.muted(nowElapsed)
        if (silent && !wasSilent) Log.i(TAG, "Mic went silent (gate=$gate)")
        if (!silent && wasSilent) Log.i(TAG, "Mic has sound again (gate=$gate)")
        logLevel(pcmBytes, nowElapsed, silent, gate)
        // Only a long press really switches the mic. A short press while muted turns the
        // light (and the switch's state file) off but leaves the mic cut, so it counts as
        // muted when either the switch says so or [MicSilence] does.
        val hwMuted = gate == true || silent
        val muteQuiet = hwMuted && gate == false

        if (room.micCameBack()) {
            Log.i(TAG, "The microphone is free again; opening it anew")
            return false
        }

        val callActive = room.callActive
        if (callActive) {
            if (!giveToCall(pcmBytes, nowElapsed)) return true
        } else opening = null

        if (!callActive) room.heard(pcmBytes.takeUnless { hwMuted })

        if (detectorGeneration != generation) {
            detector.reset()
            detectorGeneration = generation
        }

        val curState = _state.value
        val block = listenBlock(curState, nowElapsed, callActive, room.block, hwMuted, silence.taken, deaf)
        val shouldDetect = block == null
        noteBlock(block)
        keepRecent(pcmBytes, shouldDetect)

        val woke = (shouldDetect || block in SHORT_BLOCKS) && detect(pcmBytes, shouldDetect, nowElapsed)
        showState(woke, shouldDetect, hwMuted, muteQuiet)

        if (woke) nearMiss = 0f
        if (woke && !room.callActive) wake(generation)
        return true
    }

    private fun repairWhenDue(nowElapsed: Long) {
        if (deaf && nowElapsed >= repairAt) {
            repairAt = nowElapsed + REPAIR_MS
            room.repairWord()
        }
    }

    /** Once a minute. */
    private fun logLevel(pcmBytes: ByteArray, nowElapsed: Long, silent: Boolean, gate: Boolean?) {
        if (nowElapsed - micLogAt > 60_000L) {
            micLogAt = nowElapsed
            Log.i(TAG, "Mic level rms=${rms(pcmBytes)} silent=$silent gate=$gate " +
                "wake best=${"%.2f".format(maxOf(nearMiss, detector.takePeakScore()))} ($sensitivity, ${if (room.word.useOwn) "own" else "hey_muse"})")
            nearMiss = 0f
        }
    }

    /** False when the call is too far behind to take the frame. */
    private fun giveToCall(pcmBytes: ByteArray, nowElapsed: Long): Boolean {
        try {
            when (val answer = opening?.hear(pcmBytes)) {
                null -> preRollBuffer.pushFrame(pcmBytes, nowElapsed)
                WakeOpening.Answer.Wait -> Unit
                WakeOpening.Answer.Silent -> { opening = null; room.wokeAlone() }
                is WakeOpening.Answer.Speaking -> {
                    opening = null
                    Log.i(TAG, "Speech goes on after the wake word (${answer.frames.size * FRAME_MS} ms kept)")
                    answer.frames.forEach { preRollBuffer.pushFrame(it, nowElapsed) }
                }
            }
            room.frameForCall()
            return true
        } catch (_: WakeWordBacklogException) {
            room.overflow()
            return false
        }
    }

    private fun noteBlock(block: String?) {
        if (block != lastBlock) {
            Log.i(TAG, "Wake word ${if (block == null) "listening" else "off: $block"}")
            CallDiagnostics.note("wake ${block ?: "listening"}")
            lastBlock = block
        }
    }

    /** The last frames before the wake word is taken, for [WakeOpening]. */
    private fun keepRecent(pcmBytes: ByteArray, shouldDetect: Boolean) {
        if (shouldDetect) {
            recent.addLast(pcmBytes)
            if (recent.size > WakeOpening.BEFORE_MS / FRAME_MS) recent.removeFirst()
        } else recent.clear()
    }

    /** Whether the wake word was said, and counts now. */
    private fun detect(pcmBytes: ByteArray, shouldDetect: Boolean, nowElapsed: Long): Boolean {
        val readTotal = pcmBytes.size / 2
        ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer().get(frameShorts, 0, readTotal)
        if (BuildConfig.DEBUG) MicTap.push(pcmBytes)
        var woke = detector.feed(frameShorts, readTotal)
        if (woke && !shouldDetect) { woke = false; detector.reset() }
        if (!woke && shouldDetect && nowElapsed - scoreAt > 1_500L) {
            // Near misses go to the log, so a wake word that is heard but not
            // taken can be told from one that never reaches the detector.
            scoreAt = nowElapsed
            val peak = detector.takePeakScore()
            if (peak > nearMiss) nearMiss = peak
            if (peak >= 0.1f) Log.i(TAG, "Wake score ${"%.2f".format(peak)} (not taken)")
        }
        return woke
    }

    private fun showState(woke: Boolean, shouldDetect: Boolean, hwMuted: Boolean, muteQuiet: Boolean) {
        val cur = _state.value
        if (woke || cur.wakeListeningActive != shouldDetect || cur.hardwareMicMuted != hwMuted ||
            cur.micMuteQuiet != muteQuiet) {
            if (woke) detector.takePeakScore() // starts the next peak afresh
            _state.update { s ->
                s.copy(
                    wakeListeningActive = shouldDetect,
                    hardwareMicMuted = hwMuted,
                    micMuteQuiet = muteQuiet,
                )
            }
        }
    }

    private fun wake(generation: Long) {
        detector.reset()
        val before = recent.toList()
        room.woke(generation)
        if (room.callActive) opening = WakeOpening(before, FRAME_MS)
    }

    companion object {
        private const val TAG = "MuseRooms"

        /**
         * The first reason the wake word is not being listened for, or null while it is. The reason
         * goes to the log and the service dump, so a deaf device can be explained afterwards.
         */
        fun listenBlock(s: MuseRoomsUiState, now: Long, callActive: Boolean, service: String?, hwMuted: Boolean, micTaken: Boolean = false,
            deaf: Boolean = false): String? = when {
            callActive -> "call"
            service != null -> service
            now < s.postHangupGuardUntilElapsedMs -> "after_hangup"
            !s.isPaired -> "unpaired"
            s.effectiveStage != ScreenStage.STANDBY -> "screen_${s.effectiveStage.name.lowercase()}"
            s.resting && !s.restListens -> "resting"
            s.phoneCalls.talking -> "phone_call"
            hwMuted -> "mic_muted"
            micTaken -> "mic_in_use"
            deaf -> "wake_word_unreadable"
            else -> null
        }

        /** Over soon by themselves: the detector already hears along, so it is ready when they are. */
        private val SHORT_BLOCKS = setOf("call_closing", "after_hangup")
        /** Between two tries to read the owner's wake word again. */
        private const val FIRST_REPAIR_MS = 5_000L
        private const val REPAIR_MS = 60_000L
        private const val FRAME_MS = VoiceCall.FRAME_SAMPLES / 24

        /** RMS of 16-bit little-endian PCM, for the once-a-minute mic log. */
        fun rms(pcm: ByteArray): Int = WakeOpening.level(pcm).toInt()
    }
}
