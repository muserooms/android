package io.github.muserooms.talk

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.EndReason
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Muse calls the owner (`muserooms.call`): it rings, hears the answer, and a yes becomes the conversation. */
internal class MuseRing(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val calls: ActiveCall,
    private val room: Room,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) {
    /** What the ring needs of the app. */
    interface Room {
        /** The owner's phone rings or is in a call. */
        fun ownerOnPhone(): Boolean
        /** The phone the owner set for talk is not connected. */
        fun phoneAway(): Boolean
        /** The owner says their wake word for the training. */
        fun recordingVoice(): Boolean
        /** Opens a conversation: Muse speaks first ([greeting]), or it hears the answer to the ring ([answering]). */
        fun startTalk(greeting: Boolean = false, answering: Boolean = false): Boolean
        fun hangUp(reason: EndReason, expectedCall: Long? = null, chime: Boolean = true)
        /** Muse's recorded voice sounds. */
        fun voicePlaying(): Boolean
        fun stopVoice()
    }

    /** How Muse's call was answered: accepted, talking (the owner opened a conversation of their own), declined, unclear, phone (the owner's phone needs them), no_answer or cancelled; null while it rings. */
    private val museAnswer = java.util.concurrent.atomic.AtomicReference<String?>()

    /** Takes [answer] when there is none yet: a press on the button and the end of the time can come together, and only the first counts. */
    private fun settle(answer: String): Boolean = museAnswer.compareAndSet(null, answer)

    /** Whether the conversation of this ring opened, once it was accepted; the answer button has to open one first. */
    @Volatile private var opened = CompletableDeferred<Boolean>()

    /** The call whose answer said neither yes nor no; 0 when none did. */
    @Volatile private var museUnclearGen = 0L

    /**
     * `muserooms.call`: the ring card and Muse's recorded message ([speak], which looks at its condition again before
     * it plays), then the microphone opens for
     * the answer, under the ring card, for [MUSE_ANSWER_WAIT_MS] once it listens. On a clear yes
     * ("いいよ") that same call goes on as the conversation: one session, so Muse answers once. A no or silence
     * ends it ([CallCoordinator], [answered]). Words that say neither are not guessed at: the screen asks
     * for a yes or a no, and the microphone opens again, up to [MUSE_ASK_AGAIN] times. The answer
     * button opens the conversation at once.
     */
    suspend fun call(topic: String, speak: suspend (onlyIf: () -> Boolean) -> Unit): JSONObject {
        refuseWhenBusy()
        museAnswer.set(null)
        val conversation = CompletableDeferred<Boolean>()
        opened = conversation
        museUnclearGen = 0L
        _state.update { it.copy(museCalling = true, museUnclear = false, museCallTopic = topic) }
        val microphone = AnswerMicrophone()
        try {
            speak { _state.value.museCalling && museAnswer.get() == null && !room.ownerOnPhone() }
            while (museAnswer.get() == null && _state.value.museCalling && microphone.goesOn()) delay(150L)
        } finally {
            if (settle("cancelled")) {
                // Cancelled or failed: nothing may keep ringing or listening.
                microphone.close()
                room.stopVoice()
            }
            _state.update { it.copy(museCalling = false, museUnclear = false) }
        }
        // The next ring may begin while this one's conversation opens: it keeps its own answer.
        val answer = museAnswer.get()
        return result(if (answer == "accepted" && !conversation.await()) "not_opened" else answer)
    }

    /** The microphone under the ring card: it opens once the message is over, and again after an unclear answer. */
    private inner class AnswerMicrophone {
        /** The call that listens for the answer; 0 while none does. */
        private var gen = 0L
        private var askedAgain = 0
        /** Until when it may still open again after an unclear answer; 0 for the first time. */
        private var reopenUntil = 0L
        private var wait = AnswerWait(MUSE_ANSWER_WAIT_MS)

        /** One look at how it stands: false when the ring is over, with its answer settled. */
        fun goesOn(): Boolean {
            if (room.ownerOnPhone()) return over("phone")
            if (room.voicePlaying() || _state.value.museSpeaking) return true
            do {
                // The call with the unclear answer may still be closing.
                if (gen == 0L && !open()) return elapsedMs() < reopenUntil || over("no_answer")
                val unclear = museUnclearGen == gen
                if (unclear && askedAgain == MUSE_ASK_AGAIN) return over("unclear")
                if (unclear) askAgain()
            } while (unclear)
            if (!calls.isOn(gen)) return over("no_answer")
            return stillWaits()
        }

        fun close() {
            if (gen != 0L && calls.isOn(gen)) room.hangUp(EndReason.MUSE_CALL_CANCELLED, expectedCall = gen)
        }

        private fun over(answer: String): Boolean {
            settle(answer)
            return false
        }

        /** The ring card stays up. "Hey Muse" during the message opened the microphone already. */
        private fun open(): Boolean {
            if (!calls.active && !room.startTalk(answering = true)) return false
            gen = calls.gen
            return true
        }

        private fun askAgain() {
            askedAgain++
            gen = 0L
            wait = AnswerWait(MUSE_ANSWER_WAIT_MS)
            reopenUntil = elapsedMs() + ActiveCall.CLOSED_BY_MS
        }

        private fun stillWaits(): Boolean {
            // The answer time below rules while it waits, not the call's silence timer.
            calls.silenceTimer?.speech()
            // The time to answer runs from when the microphone listens, not while it connects.
            val heard = _state.value
            if (!wait.over(elapsedMs(), heard.callPhase == CallPhase.LISTENING, heard.micRms, heard.callPhase == CallPhase.THINKING)) return true
            // Unless the owner answered in this very moment.
            if (settle("no_answer")) room.hangUp(EndReason.NO_ANSWER, expectedCall = gen)
            return false
        }
    }

    private fun refuseWhenBusy() {
        fun busy(why: String): Nothing = throw CommandFailure("busy", "The Echo Show cannot call now: $why. Try later, or pin a note with display.card.")
        val st = _state.value
        if (calls.active) busy("a conversation is on")
        if (room.recordingVoice()) busy("the owner is recording their wake word, which takes about 3 minutes")
        if (st.phoneCalls.ringing != null) busy("the owner's phone is ringing")
        if (room.ownerOnPhone()) busy("the owner is on the phone")
        if (room.phoneAway()) busy("the owner's phone is away")
        if (st.museCalling || st.museConnecting) busy("it is already calling")
        // The owner chose not to be heard: no ring that opens the microphone.
        if (st.resting && !st.restListens) busy("the owner has set the Echo Show to rest")
    }

    private fun result(answer: String?): JSONObject {
        fun ended(answer: String, note: String) = JSONObject().put("answer", answer).put("note", note)
        return when (answer) {
            "accepted" -> ended("accepted", "They said yes and the conversation is on: go on to your point. " +
                "They have heard your call, so do not ask again.")
            "talking" -> ended("accepted", "The owner began to talk to you on their own while you called: that conversation is on. " +
                "Hear them first, then come to your point.")
            "declined" -> ended("declined", "The owner cannot talk now.")
            "unclear" -> ended("unclear", "They said something, but not whether it is a yes or a no, so the conversation did not start. " +
                "Take it as neither: write to them in the chat, or try later.")
            "not_opened" -> ended("no_answer", "They pressed the answer button, but the conversation could not open. " +
                "Write to them in the chat, or try later.")
            "phone" -> ended("no_answer", "The owner's phone rang or is in a call, so your call ended. Try later, or pin a note with display.card.")
            else -> ended("no_answer", "No answer. Try later, or pin a note with display.card.")
        }
    }

    /** The owner's first words to Muse's call: a yes goes on as the conversation in this call, a no ends it, and null (neither) has [call] ask again. */
    fun answered(yes: Boolean?, callGen: Long) {
        if (!_state.value.museCalling || museAnswer.get() != null || museUnclearGen == callGen) return
        if (yes == null) {
            Log.i(TAG, "Muse's call: the answer was not clear")
            _state.update { it.copy(museUnclear = true) }
            museUnclearGen = callGen
            // Muse heard the words as talk: this call closes before it replies to them.
            room.hangUp(EndReason.MUSE_CALL_UNCLEAR, expectedCall = callGen, chime = false)
            return
        }
        if (!settle(if (yes) "accepted" else "declined")) return
        if (yes) opened.complete(true)
        Log.i(TAG, "Muse's call: ${if (yes) "accepted" else "declined"} by voice")
        // The conversation opens on the right at once, as one answered by the button.
        _state.update { it.copy(museCalling = false, museCallTalk = yes) }
        if (!yes) room.hangUp(EndReason.MUSE_CALL_DECLINED)
    }

    /** The owner opens a conversation of their own instead of answering. */
    fun takenByOwner() {
        if (!_state.value.museCalling) return
        settle("talking")
        _state.update { it.copy(museCalling = false) }
    }

    /** The answer button on Muse's call: a conversation where Muse speaks first. */
    fun accept() {
        if (!_state.value.museCalling || !settle("accepted")) return
        val conversation = opened
        // The card stays while the conversation connects.
        _state.update { it.copy(museCalling = false, museConnecting = true) }
        openConversation(conversation)
    }

    /** The decline button on Muse's call. */
    fun decline() {
        if (!_state.value.museCalling || !settle("declined")) return
        _state.update { it.copy(museCalling = false) }
        if (calls.active) room.hangUp(EndReason.MUSE_CALL_DECLINED) else room.stopVoice()
    }

    /**
     * The answer button: a conversation where Muse speaks first. A call already listening for the
     * answer has heard nothing yet, so it closes first; Muse answers in one session only.
     * [conversation] learns whether one is on, so [call] does not tell Muse of one that never opened.
     */
    private fun openConversation(conversation: CompletableDeferred<Boolean>) {
        if (calls.active) room.hangUp(EndReason.MUSE_CALL_ANSWERED)
        room.stopVoice()
        scope.launch {
            try {
                val until = elapsedMs() + ActiveCall.CLOSED_BY_MS
                while (elapsedMs() < until) {
                    if (room.startTalk(greeting = true)) { conversation.complete(true); return@launch }
                    // The owner began a conversation of their own meanwhile.
                    if (calls.active) { conversation.complete(true); return@launch }
                    delay(150L)
                }
                Log.i(TAG, "Muse's call: the conversation could not open")
            } finally {
                _state.update { it.copy(museConnecting = false) }
            }
        }.invokeOnCompletion { conversation.complete(false) }
    }

    private companion object {
        const val TAG = "MuseRooms"
        /** How long the microphone listens for the answer to Muse's call. */
        const val MUSE_ANSWER_WAIT_MS = 15_000L
        /** How often an unclear answer is asked for again: the room's own talk must not keep the microphone open. */
        const val MUSE_ASK_AGAIN = 2
    }
}
