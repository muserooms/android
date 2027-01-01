package io.github.muserooms.talk

import android.util.Log
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.muse.protocol.CallSilenceTimer
import io.github.muserooms.muse.protocol.VoiceCallEvent
import io.github.muserooms.muse.rtc.VideoCallEvent
import io.github.muserooms.phone.PhoneWords
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.state.picturesLine
import io.github.muserooms.words.EndWords
import io.github.muserooms.words.Questions
import io.github.muserooms.words.SameWords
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
            is VoiceCallEvent.WorkingChanged -> { if (ev.working) transcript.userSpoke(); updateCall { state ->
                when {
                    ev.working && state.callPhase != CallPhase.SPEAKING -> state.copy(callPhase = CallPhase.THINKING)
                    !ev.working && state.callPhase == CallPhase.THINKING -> state.copy(callPhase = CallPhase.LISTENING)
                    else -> state
                }
            } }
            is VoiceCallEvent.TranscriptDelta -> {
                onTalk()
                val text = transcript.update(ev.responseId, sanitizeDisplayText(ev.text), final = false)
                // The silence timer reads Muse's reply only, not the user's lines around it.
                waitAfter(transcript.lastReply)
                updateCall { it.copy(callPhase = CallPhase.SPEAKING, transcriptText = text) }
            }
            is VoiceCallEvent.TranscriptDone -> {
                val cleaned = sanitizeDisplayText(ev.text)
                if (cleaned.isNotEmpty()) {
                    waitAfter(cleaned)
                    val text = transcript.update(ev.responseId, cleaned, final = true)
                    updateCall { it.copy(transcriptText = text) }
                }
            }
            is VoiceCallEvent.UserTranscript -> {
                val cleaned = sanitizeDisplayText(ev.text)
                // Muse called the owner: a clear yes ("いいよ") goes on as the conversation, in this same
                // call (one session); a no ends it, and words that say neither are asked for again. The words are the answer only: not a
                // quick action, an end word ("大丈夫"), or an answer to a question on screen.
                val museAnswer = cleaned.isNotBlank() && _state.value.museCalling
                // "Hey Muse, next song": the device runs it and the call closes without the card.
                // In a phone call, "電話切って" ends that call also later in the talk.
                if (!museAnswer && onPictureWords(cleaned)) return
                val phoneHeld = _state.value.phoneHeld
                val early = !transcript.hasUserLine || phoneHeld && PhoneWords.endCall(cleaned, first = false)
                if (!museAnswer && early && cleaned.isNotBlank() && onQuickAction(cleaned)) {
                    CallDiagnostics.record("call", "quick_action")
                    return
                }
                if (museAnswer) {
                    val yes = OwnerAsk.museCallAnswer(cleaned)
                    Log.i("MuseRoomsCall", "Muse's call answered: ${when (yes) { true -> "yes"; false -> "no"; null -> "unclear" }} (${cleaned.length} chars)")
                    onMuseAnswer(yes)
                    if (yes != true) {
                        CallDiagnostics.record("call", if (yes == false) "muse_call_declined" else "muse_call_unclear")
                        return
                    }
                }
                if (!museAnswer && cleaned.isNotBlank() && onChatWords(cleaned)) return
                // A question on screen (Muse reading the notices, a widget's hosts): "いいよ", "今後も許可" or "だめ" answers it.
                if (cleaned.isNotBlank() && !museAnswer) OwnerAsk.answerByVoice(cleaned)
                // "Hey Muse ... never mind": the first words being only an end word close
                // the call before the conversation card opens for nothing.
                val endWord = !museAnswer && EndWords.matches(cleaned, first = !transcript.hasUserLine, phoneHeld = phoneHeld, name = _state.value.museName)
                if (endWord) {
                    CallDiagnostics.record("call", "end_word")
                    onEndWord()
                }
                if (cleaned.isNotEmpty() && !endWord) {
                    if (transcript.hasUserLine) { onTalk(); onMoreSaid() }
                    CallDiagnostics.record("call", "user_transcript")
                    val text = transcript.addUser(ev.itemId, cleaned)
                    updateCall { it.copy(transcriptText = text) }
                }
            }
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
        val answer = said.here && OwnerAsk.answerByVoice(text)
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

/**
 * The captions: Muse's replies and what the user said, oldest first. User lines start with
 * [USER_LINE] so the screen can set them apart.
 *
 * The user's words arrive as text only later, often after Muse has begun to answer them. So their place is kept
 * when Muse takes them in ([userSpoke]), and the text goes there. Without a kept place they were said last.
 */
internal class CallTranscript {
    /** A user line without text is a place that is kept. */
    private class Line(val user: Boolean, val key: String, var text: String, val pictures: String = "")
    private val lines = ArrayList<Line>()
    private var anonymous = 0L

    /** The reply being spoken now, for the silence timer. */
    var lastReply = ""
        private set
    /** Whether the user has said anything this call; trimming old captions does not undo it. */
    var hasUserLine = false
        private set

    @Synchronized fun update(id: String?, text: String, final: Boolean): String {
        val key = id?.let { "id:$it" } ?: "anonymous:$anonymous"
        val line = lines.lastOrNull { !it.user && it.key == key } ?: Line(false, key, "").also { lines.add(it) }
        line.text = (if (final) text else line.text + text).takeLast(2400)
        lastReply = line.text
        // Muse reads out what it wrote.
        if (final) lines.filter { it.key.startsWith(WRITTEN) && SameWords.covered(it.text, listOf(line.text)) }
            .forEach { if (it.pictures.isEmpty()) lines.remove(it) else it.text = "" }
        if (id == null && final) anonymous++
        return render()
    }

    /** Muse takes in something the user said; its words come later with [addUser], or came just before. */
    @Synchronized fun userSpoke() {
        if (lines.lastOrNull()?.user != true) lines.add(Line(true, "", ""))
    }

    private val Line.isKept get() = user && text.isEmpty()

    @Synchronized fun addUser(id: String?, text: String): String {
        hasUserLine = true
        val said = Line(true, "user:$id", text)
        val at = lines.indexOfLast { it.isKept }
        if (at >= 0) lines[at] = said else lines.add(said)
        // An older place was for a sound that was no words.
        lines.removeAll { it.isKept }
        return render()
    }

    /** What Muse wrote in the chat, unless it said the same. */
    @Synchronized fun addMessage(id: String, text: String, media: List<ChatMedia> = emptyList()): String? {
        val key = WRITTEN + id
        // Its words may have been spoken; its pictures were not.
        if (media.isNotEmpty() && lines.none { it.key == key }) {
            val spoken = SameWords.covered(text, lines.filter { !it.user }.takeLast(8).map { it.text })
            lines.add(Line(false, key, if (spoken) "" else text, picturesLine(media)))
            return render()
        }
        if (lines.any { it.key == key } || SameWords.covered(text, lines.filter { !it.user }.takeLast(8).map { it.text })) return null
        lines.add(Line(false, key, text))
        return render()
    }

    private fun shown(l: Line) = if (l.user) "$USER_LINE${l.text}" else listOf(l.text, l.pictures).filter { it.isNotEmpty() }.joinToString("\n")

    private fun render(): String {
        while (lines.size > 1 && lines.drop(1).sumOf { shown(it).length + 2 } >= 2400) lines.removeAt(0)
        return lines.filterNot { it.isKept }.joinToString("\n\n") { shown(it) }.takeLast(2400)
    }

    private companion object { const val WRITTEN = "chat:" }
}

internal fun sanitizeDisplayText(raw: String): String =
    buildString(raw.length) {
        for (ch in raw) {
            if (ch == '\n' || ch == '\t' || ch.code >= 0x20) append(ch)
        }
    }
