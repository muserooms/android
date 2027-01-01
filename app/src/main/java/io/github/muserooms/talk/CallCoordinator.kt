package io.github.muserooms.talk

import android.util.Log
import io.github.muserooms.ask.OwnerAnswers
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.muse.protocol.CallSilenceTimer
import io.github.muserooms.muse.protocol.VoiceCallEvent
import io.github.muserooms.muse.rtc.VideoCallEvent
import io.github.muserooms.phone.PhoneWords
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.words.EndWords
import io.github.muserooms.words.Questions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class CallCoordinator(
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val active: () -> Boolean,
    private val silenceTimer: CallSilenceTimer,
    /** The user's first words were only an end word ("never mind"): close the call. */
    private val onEndWord: () -> Unit = {},
    /** The user's first words were only a quick action ("next song"); true when the device took it. */
    private val onQuickAction: (String) -> Boolean = { false },
    /** The user answers a question on the screen ("いいよ", "だめ"), at any point; true when it was one. */
    private val onAnswer: (String) -> Boolean = { false },
    /** The user wants a picture of this conversation on the whole screen, the next one, or none ("次"), at any point; true when it was done. */
    private val onPictureWords: (String) -> Boolean = { false },
    /** The user asked for another chat ("back to main"), at any point; true when the device took it. */
    private val onChatWords: (String) -> Boolean = { false },
    /** Muse started speaking, or the user said more: the conversation shows. */
    private val onTalk: () -> Unit = {},
    /** The user said more than the first words: not a quick action any more, whatever Muse runs. */
    private val onMoreSaid: () -> Unit = {},
    /** The owner's first words while Muse's call waits for an answer: a yes, a no, or null when they do not say which. */
    private val onMuseAnswer: (Boolean?) -> Unit = {},
    private val playReady: () -> Unit,
) {
    private val transcript = CallTranscript()

    /** A message Muse wrote in this chat; false when it was spoken. */
    fun onMessage(m: ThreadMessages.Message): Boolean {
        val text = transcript.addMessage(m.id, m.text, m.media) ?: return false
        // Time to read it.
        waitAfter(m.text)
        updateCall { it.copy(transcriptText = text) }
        return true
    }

    /** The silence is counted anew after Muse's [reply], and longer when it is a question. The timer itself knows few of them. */
    private fun waitAfter(reply: String) = silenceTimer.reply(if (Questions.endsIn(reply)) "?" else reply.takeLast(32))

    private inline fun updateCall(change: (MuseRoomsUiState) -> MuseRoomsUiState) {
        _state.update { if (active() && it.callPhase != CallPhase.IDLE) change(it) else it }
    }

    /** Something the owner said came by the chat. */
    private var heard = false

    private fun ready(transport: String? = null) {
        CallDiagnostics.record("call", if (transport == null) "voice_ready" else "video_ready")
        playReady()
        updateCall { it.copy(callPhase = CallPhase.LISTENING, videoTransport = transport ?: it.videoTransport) }
    }

    private fun audioLevel(rms: Int, speaking: Boolean) = updateCall { state ->
        val phase = when {
            speaking -> CallPhase.SPEAKING
            state.callPhase == CallPhase.SPEAKING -> CallPhase.LISTENING
            else -> state.callPhase
        }
        if (state.micRms == rms && state.callPhase == phase) state
        else state.copy(micRms = rms, callPhase = phase)
    }

    fun onVoice(ev: VoiceCallEvent) {
        if (!active() || _state.value.callPhase == CallPhase.IDLE) return
        when (ev) {
            is VoiceCallEvent.Ready -> ready()
            is VoiceCallEvent.WorkingChanged -> onWorking(ev.working)
            is VoiceCallEvent.TranscriptDelta -> onReplyPart(ev)
            is VoiceCallEvent.TranscriptDone -> onReplyDone(ev)
            is VoiceCallEvent.UserTranscript -> onSaid(ev.itemId, sanitizeDisplayText(ev.text))
            is VoiceCallEvent.AudioLevel -> audioLevel(ev.micRms, ev.speaking)
            is VoiceCallEvent.PlaybackFlushed -> {
                // The user spoke over the reply.
                transcript.userSpoke()
                updateCall { it.copy(callPhase = CallPhase.LISTENING) }
            }
            is VoiceCallEvent.ResponseStarted,
            is VoiceCallEvent.ResponseDone,
            is VoiceCallEvent.AudioChunk,
            VoiceCallEvent.InputSuppressed -> Unit
        }
    }

    private fun onWorking(working: Boolean) {
        if (working) transcript.userSpoke()
        updateCall { state ->
            when {
                working && state.callPhase != CallPhase.SPEAKING -> state.copy(callPhase = CallPhase.THINKING)
                !working && state.callPhase == CallPhase.THINKING -> state.copy(callPhase = CallPhase.LISTENING)
                else -> state
            }
        }
    }

    private fun onReplyPart(part: VoiceCallEvent.TranscriptDelta) {
        onTalk()
        val text = transcript.update(part.responseId, sanitizeDisplayText(part.text), final = false)
        // The silence timer reads Muse's reply only, not the user's lines around it.
        waitAfter(transcript.lastReply)
        updateCall { it.copy(callPhase = CallPhase.SPEAKING, transcriptText = text) }
    }

    private fun onReplyDone(reply: VoiceCallEvent.TranscriptDone) {
        val cleaned = sanitizeDisplayText(reply.text)
        if (cleaned.isEmpty()) return
        waitAfter(cleaned)
        val text = transcript.update(reply.responseId, cleaned, final = true)
        updateCall { it.copy(transcriptText = text) }
    }

    /**
     * What the user said is for the device, or else part of the talk. While Muse calls it is the answer only: not a
     * quick action, an end word ("大丈夫"), or an answer to a question on screen.
     */
    private fun onSaid(itemId: String?, said: String) {
        if (said.isBlank()) return
        if (if (_state.value.museCalling) answersMuse(said) else !isForDevice(said)) addToTalk(itemId, said)
    }

    /**
     * Muse called the owner: a clear yes ("いいよ") goes on as the conversation, in this same call (one session), and is
     * true; a no ends it, and words that say neither are asked for again.
     */
    private fun answersMuse(said: String): Boolean {
        val yes = OwnerAnswers.museCall(said)
        Log.i("MuseRoomsCall", "Muse's call answered: ${when (yes) { true -> "yes"; false -> "no"; null -> "unclear" }} (${said.length} chars)")
        onMuseAnswer(yes)
        if (yes != true) CallDiagnostics.record("call", if (yes == false) "muse_call_declined" else "muse_call_unclear")
        return yes == true
    }

    /** The device does what the words ask for, or the talk ends with them: they are not shown. */
    private fun isForDevice(said: String): Boolean {
        if (onPictureWords(said)) return true
        val phoneHeld = _state.value.phoneHeld
        // "Hey Muse, next song": the device runs it and the call closes without the card.
        // In a phone call, "電話切って" ends that call also later in the talk.
        val early = !transcript.hasUserLine || phoneHeld && PhoneWords.endCall(said, first = false)
        if (early && onQuickAction(said)) {
            CallDiagnostics.record("call", "quick_action")
            return true
        }
        if (onChatWords(said)) return true
        // A question on screen (Muse reading the notices, a widget's hosts): "いいよ", "今後も許可" or "だめ" answers it. Muse hears it too.
        onAnswer(said)
        // "Hey Muse ... never mind": the first words being only an end word close
        // the call before the conversation card opens for nothing.
        if (!EndWords.matches(said, first = !transcript.hasUserLine, phoneHeld = phoneHeld, name = _state.value.museName)) return false
        CallDiagnostics.record("call", "end_word")
        onEndWord()
        return true
    }

    private fun addToTalk(itemId: String?, said: String) {
        if (transcript.hasUserLine) { onTalk(); onMoreSaid() }
        CallDiagnostics.record("call", "user_transcript")
        val text = transcript.addUser(itemId, said)
        updateCall { it.copy(transcriptText = text) }
    }

    /**
     * The owner's words in a conversation with video, which has no words of its own: they come by the chat, later and
     * perhaps typed on another device. So they show as captions and can end the talk, but run nothing. Only those said
     * [ThreadMessages.Heard.here] answer a question, and the pictures of the conversation go by all.
     * [fromStart]: nothing said before can have been missed.
     */
    fun onHeard(said: ThreadMessages.Heard, fromStart: Boolean) {
        val text = said.text
        if (!active() || _state.value.callPhase == CallPhase.IDLE || _state.value.museCalling) return
        // "発信" to the call card. "やめて" answers it too, and is then no goodbye.
        val answer = said.here && onAnswer(text)
        if (!answer && onPictureWords(text)) {
            Log.i("MuseRoomsCall", "The owner's words were for the pictures")
            heard = true
            return
        }
        val endWord = !answer && EndWords.matches(text, first = fromStart && !heard, phoneHeld = _state.value.phoneHeld, name = _state.value.museName)
        heard = true
        Log.i("MuseRoomsCall", "The owner's words came by the chat: ${text.length} chars, here: ${said.here}, answer: $answer, end word: $endWord")
        if (endWord) {
            CallDiagnostics.record("call", "end_word")
            onEndWord()
        } else {
            val shown = transcript.addUser(null, text)
            updateCall { it.copy(transcriptText = shown) }
        }
    }

    fun onVideo(ev: VideoCallEvent) {
        if (!active() || _state.value.callPhase == CallPhase.IDLE) return
        when (ev) {
            is VideoCallEvent.Connected -> ready(ev.transport)
            is VideoCallEvent.VideoFrame -> updateCall {
                if (it.liveVideoWidth == ev.width && it.liveVideoHeight == ev.height) it
                else it.copy(liveVideoWidth = ev.width, liveVideoHeight = ev.height)
            }
            is VideoCallEvent.AudioLevel -> audioLevel(ev.micRms, ev.speaking)
        }
    }
}

internal fun sanitizeDisplayText(raw: String): String =
    buildString(raw.length) {
        for (ch in raw) {
            if (ch == '\n' || ch == '\t' || ch.code >= 0x20) append(ch)
        }
    }
