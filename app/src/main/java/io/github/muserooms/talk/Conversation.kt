package io.github.muserooms.talk

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.R
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.EndReason
import io.github.muserooms.link.EndCallSender
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.phone.CallAside
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How a conversation begins, which decides what it does first. */
internal sealed interface Opening {
    /** When the guard of the wake word heard it: what was heard before a change starts nothing. Null: not by voice. */
    val wakeGeneration: Long? get() = null

    /** By the owner at the screen. [threadId]: the chat an admin command named, or null for the one that is chosen. */
    data class Tap(val threadId: String? = null) : Opening
    data class WakeWord(override val wakeGeneration: Long) : Opening
    /** The answer button on Muse's call: Muse speaks first. */
    data object MuseFirst : Opening
    /** It listens for the answer to Muse's call, under the ring card. */
    data object Answer : Opening
    /** In the owner's phone call, which is held for it ([CallAside]). */
    data class InPhoneCall(override val wakeGeneration: Long) : Opening
}

/** One conversation as it was asked for. What is chosen on the screen while it connects applies to the next one. */
internal class CallRequest(
    val gen: Long,
    val pairing: SavedPairing,
    val store: GadgetStateStore,
    val opening: Opening,
    /** The chats of the app; the chosen one counts unless [threadId] names another. */
    val chats: ChatTargets?,
    val startedAt: Long,
    val video: Boolean,
) {
    val ownerKey: String get() = pairing.pairingId
    val threadId: String? = (opening as? Opening.Tap)?.threadId
    /** The owner may still be speaking when it opens. */
    val byWake: Boolean get() = opening.wakeGeneration != null
    /** The chat it runs in; null for the main one. */
    val destination: String? = threadId ?: chats?.threadId
}

/**
 * A conversation with Muse from its start to its end: whether it may start, what the screen, the microphone and the
 * sounds do when it starts, ends or fails, and hanging up. What goes on in between is [Talk].
 */
internal class Conversation(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val calls: ActiveCall,
    private val store: () -> GadgetStateStore?,
    private val room: Room,
    private val device: CallDevice,
    private val preRollBuffer: PreRollFrameBuffer,
    private val wakeCalls: WakeCallGuard,
    private val quick: QuickRequests,
    private val ends: EndCallSender,
    private val texts: AppTexts,
    private val resetVideo: () -> Unit,
    private val newTalk: (CallRequest) -> Talk,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) {
    /** What the conversation needs of the app around it. */
    interface Room {
        /** The owner's phone rings or is in a call. */
        fun ownerOnPhone(): Boolean
        /** The phone the owner set for talk is not connected. */
        fun phoneAway(): Boolean
        /** The screen shows that no conversation can start. */
        fun refused()
        /** Tries the control link again at once. */
        fun retryLink()
        /** Stops Muse's recorded voice and any sound it plays. */
        fun silence()
        /** The owner talks to Muse on their own: her call, if it rings, is over. */
        fun endRing()
        /** The conversation of [request] is over because of [failure], not because somebody ended it. */
        fun failed(request: CallRequest, failure: CallFailure)
        /** Gets ready for the next conversation, [delayMs] after this one. */
        fun prepareNext(delayMs: Long)
    }

    /** The conversation itself, from the connection to the last word. */
    interface Talk {
        /** Returns when it is over, with the reason. What it launches in [scope] ends with it. */
        suspend fun run(scope: CoroutineScope): EndReason
        /** Closes the connection and the speaker. */
        fun close()
    }

    /** False when it cannot start now; the screen says why where the owner can do something about it. */
    fun start(opening: Opening = Opening.Tap()): Boolean {
        val threadId = (opening as? Opening.Tap)?.threadId
        if (threadId != null && threadId.isBlank()) return false
        val inPhoneCall = opening is Opening.InPhoneCall
        if (refuses(inPhoneCall)) return false
        val st = store() ?: return false
        val pairing = readyPairing(st) ?: return false

        // Capture once, before any connection work. Changes while dialing apply to the next call.
        val state = _state.value
        if (state.pairedOwnerKey != pairing.pairingId) return false
        val chats = state.chats
        if (threadId == null && chats == null) {
            _state.update { if (it.errorSeverity != ErrorSeverity.NONE) it else it.copy(
                problem = Problem(Problem.Kind.NOTE, texts.get(R.string.error_cannot_load_chats, "Cannot start call because chat destinations could not be loaded"))) }
            return false
        }
        val callGen = calls.begin(pairing.pairingId) { armCapture(opening.wakeGeneration) }
        if (callGen == 0L) return false
        // "Hey Muse" while Muse's call rings answers it: the ring card stays until a clear yes.
        // A tap opens the owner's own conversation, so the ring ends. The call listening for the
        // answer keeps it too.
        if (opening is Opening.Tap || opening == Opening.MuseFirst) room.endRing()
        // Muse's recorded voice gives way to the conversation; the call keeps the music down.
        room.silence()

        if (!calls.isOn(callGen)) return false
        // It may have rung since [refuses] looked, when there was no conversation to end yet.
        if (!inPhoneCall && room.ownerOnPhone()) {
            hangUp(EndReason.PHONE_RINGING, expectedCall = callGen, chime = false)
            return false
        }
        CallDiagnostics.record("call", if (opening.wakeGeneration != null) "wake" else "manual")
        // Muse's first words come on the voice call, which can ask for them. The one that hears the answer to Muse's call
        // is by voice too: it reads the owner's words. In a phone call the call's card keeps the screen, so the video had no place.
        val video = _state.value.run { videoCallEnabled && !museCalling } && (opening is Opening.Tap || opening is Opening.WakeWord)
        val request = CallRequest(callGen, pairing, st, opening, chats, startedAt = elapsedMs(), video)
        device.wakeDisplayAndBringToFront()
        if (!request.byWake) device.playStart()
        showConnecting(request)

        var ended = EndReason.CANCELLED
        val launchedJob = scope.launch { converse(this, request) { ended = it } }
        // Also when it is hung up before it began. What the owner or the app asked for counts, not how the call took it.
        launchedJob.invokeOnCompletion { CallDiagnostics.record("call", (calls.whyStopped(callGen) ?: ended).code) }
        calls.attach(callGen, launchedJob)
        return true
    }

    /** Whether something keeps the owner from talking to Muse now, besides the setup. */
    private fun refuses(inPhoneCall: Boolean): Boolean {
        // Muse cannot be reached (grey mark): no conversation until the link is back. Try at once.
        if (_state.value.linkBlocksTalk) {
            Log.i(TAG, "Call refused: Muse is not connected")
            room.refused()
            if (_state.value.networkUp) room.retryLink()
            return true
        }
        // The owner is on the phone, or about to be: what is said there must not reach Muse.
        if (!inPhoneCall && room.ownerOnPhone()) {
            Log.i(TAG, "Call refused: the owner is on the phone")
            room.refused()
            return true
        }
        // The owner's phone is away: nobody may start a conversation until it connects again.
        if (room.phoneAway()) {
            Log.i(TAG, "Call refused: the set phone is not connected")
            room.refused()
            return true
        }
        return elapsedMs() < _state.value.postHangupGuardUntilElapsedMs
    }

    /** The pairing, or null when the pairing or the microphone is missing; the screen then says so. */
    private fun readyPairing(st: GadgetStateStore): SavedPairing? {
        val pairing = st.loadPairing()
        if (pairing == null) {
            _state.update { it.copy(setupOverrideStep = if (it.hasSdkToken) 2 else 1) }
            return null
        }
        if (!_state.value.hasMicPermission) {
            // Only a note: the next tap must work as soon as it is granted.
            _state.update { it.copy(problem = Problem(Problem.Kind.NOTE, texts.get(R.string.error_mic_permission, "Microphone permission is not granted"))) }
            room.refused()
            return null
        }
        return pairing
    }

    /** Under the lock of [calls], right before the call counts as on. */
    private fun armCapture(wakeGeneration: Long?): Boolean {
        if (elapsedMs() < _state.value.postHangupGuardUntilElapsedMs) return false
        if (!wakeCalls.accepts(wakeGeneration)) return false
        // Arm capture before exposing the call so a concurrent disable cannot be undone.
        // A hang-up racing the previous start can leave capture on with no call; clear it first.
        preRollBuffer.reset()
        preRollBuffer.startCapture(
            includePreRoll = false,
            // The connect sound of Muse's own apps plays at once, by the wake word or a tap;
            // the microphone waits it out so the sound is not sent as speech.
            // After the wake word the sound waits for a pause instead (see WakeOpening).
            muteUntilElapsedMs = if (wakeGeneration != null) 0L else elapsedMs() + device.startSoundMs(),
        )
        wakeCalls.reset()
        return true
    }

    private fun showConnecting(request: CallRequest) = _state.update { s ->
        if (calls.isOn(request.gen)) {
            s.copy(
                callPhase = CallPhase.CONNECTING,
                museCallTalk = request.opening == Opening.MuseFirst,
                talkHasVideo = request.video,
                museConnecting = false,
                activeChatName = if (request.threadId != null) texts.get(R.string.chat_temporary, "Temporary") else requireNotNull(request.chats).selected,
                hangupSeconds = 0,
                transcriptText = "",
                liveVideoActive = false,
                videoTransport = "",
                problem = null,
                callFailure = null,
            )
        } else s
    }

    private suspend fun converse(scope: CoroutineScope, request: CallRequest, ended: (EndReason) -> Unit) {
        val callGen = request.gen
        val release = device.keepAwake()
        val talk = newTalk(request)
        var failure: CallFailure? = null
        try {
            ended(talk.run(scope))
            if (!opened()) failure = CallFailure.of(opened = false, error = null)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            failure = CallFailure.of(opened(), e)
            ended(EndReason.TIMEOUT)
            if (calls.isOn(callGen)) _state.update {
                if (ends.showsWarning(it)) it else it.copy(
                    problem = Problem(Problem.Kind.OTHER, texts.get(R.string.error_call_timeout, "Call processing timed out")),
                )
            }
        } catch (_: CancellationException) {
        } catch (e: Exception) {
            failure = CallFailure.of(opened(), e)
            ended(EndReason.FAILED)
            Log.w(TAG, "Call failed: ${e.javaClass.simpleName}: ${e.message}")
            if (calls.isOn(callGen)) {
                _state.update {
                    if (ends.showsWarning(it)) it else it.copy(
                        problem = Problem(Problem.Kind.OTHER, texts.format(R.string.error_call_failed, "Call error: %1\$s", e.message ?: texts.get(R.string.error_disconnected_short, "disconnected"))),
                    )
                }
            }
        } finally {
            val endedAsActiveCall = calls.finish(callGen)
            talk.close()
            if (endedAsActiveCall) {
                resetCallState(elapsedMs() + ActiveCall.POST_HANGUP_GUARD_MS)
                device.playEnd()
                room.prepareNext(500L)
                failure?.let { room.failed(request, it) }
            }
            release()
        }
    }

    /** Muse has answered in the conversation that is on. */
    private fun opened() = _state.value.callPhase.let { it != CallPhase.CONNECTING && it != CallPhase.WAKING_VM }

    fun bargeIn() {
        val call = calls.session ?: return
        scope.launch {
            try {
                call.bargeIn()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /** [movingTo]: the chat a next conversation opens in right away; the screen shows it connecting. */
    fun hangUp(reason: EndReason = EndReason.USER_HANGUP, expectedCall: Long? = null, chime: Boolean = true, movingTo: String? = null) {
        val guardUntil = elapsedMs() + ActiveCall.POST_HANGUP_GUARD_MS
        val stopped = calls.stop(expectedCall, reason) { _state.value.callPhase != CallPhase.IDLE } ?: return

        resetCallState(if (movingTo == null) guardUntil else 0L, movingTo)
        if (stopped.wasActive && chime) device.playEnd()

        // Leave the transport and playback owner alive until end-call completes.
        stopped.session?.requestHangup(reason.code) ?: stopped.job?.cancel()
        if (stopped.wasActive && movingTo == null) room.prepareNext(700L)
    }

    private fun resetCallState(guardUntil: Long, movingTo: String? = null) {
        quick.callOver()
        preRollBuffer.reset()
        wakeCalls.reset()
        resetVideo()
        _state.update {
            it.copy(
                callPhase = if (movingTo == null) CallPhase.IDLE else CallPhase.CONNECTING,
                activeChatName = movingTo ?: it.activeChatName,
                transcriptText = if (movingTo == null) it.transcriptText else "",
                quickPending = false,
                hangupSeconds = 0,
                micRms = 0,
                liveVideoActive = false,
                videoTransport = "",
                postHangupGuardUntilElapsedMs = guardUntil,
                // The conversation took the place of the warning; the wake word is still paused.
            ).let { s -> if (s.errorMessage.isEmpty()) ends.withoutError(s) else s }
        }
    }

    private companion object { const val TAG = "MuseRooms" }
}
