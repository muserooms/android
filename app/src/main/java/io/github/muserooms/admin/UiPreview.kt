package io.github.muserooms.admin

import android.content.Context
import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.music.BluetoothMusic
import io.github.muserooms.phone.CallFace
import io.github.muserooms.phone.CallSamples
import io.github.muserooms.room.PinnedNotes
import io.github.muserooms.service.CallPhase
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.USER_LINE
import io.github.muserooms.talk.CallFailure
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Puts the screen into a sample state, for screenshots and checks (ACTION_PREVIEW_UI). Not part of what the app does. */
internal class UiPreview(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val texts: AppTexts,
    private val notes: PinnedNotes,
    private val context: () -> Context?,
    private val room: Room,
) {
    /** The real app behind the samples. */
    interface Room {
        val phoneConnected: Boolean
        fun hangUp(reason: String)
        /** Shows the saved pairing again. */
        fun showSaved()
    }

    private var previewStream: Job? = null
    /** What the samples stand in for, to put back at "reset". */
    private var previewFace: CallFace? = null
    private var previewMuseName: String? = null
    private var previewVideo: Boolean? = null
    private var previewLink: Boolean? = null

    private fun previewSamples() = PreviewSamples.of(context()?.resources?.configuration?.locales?.get(0) ?: Locale.ENGLISH)

    fun show(mode: String) {
        previewStream?.cancel()
        BluetoothMusic.previewForUi(previewSamples().takeIf { mode == "now_playing" })
        when (mode) {
            "streaming" -> {
                // Words arrive a few characters at a time, as in a real reply, to check the captions move.
                val user = "${USER_LINE}今日の予定を教えて\n\n"
                val reply = "おはようございます。今日の東京は晴れで、最高気温は14度です。10時から設計レビュー、" +
                    "午後は資料の見直しがあります。夕方から少し冷えるので、上着があると安心です。" +
                    "ほかに確かめたいことはありますか？"
                _state.update { it.copy(callPhase = CallPhase.SPEAKING, transcriptText = user) }
                previewStream = scope.launch {
                    var i = 0
                    while (i < reply.length) {
                        i = (i + 3).coerceAtMost(reply.length)
                        val text = user + reply.substring(0, i)
                        _state.update { it.copy(transcriptText = text) }
                        delay(90L)
                    }
                }
            }
            "standby" -> {
                room.hangUp("ui_preview")
                _state.update {
                    it.copy(
                        hasSdkToken = true,
                        isPaired = true,
                        linkConnected = true,
                        linkStatusText = texts.format(R.string.status_connected, "%1\$s connected", "Muse"),
                        callPhase = CallPhase.IDLE,
                        hangupSeconds = 0,
                        setupOverrideStep = null,
                        errorSeverity = ErrorSeverity.NONE,
                    )
                }
            }
            "speaking" -> _state.update {
                it.copy(
                    callPhase = CallPhase.SPEAKING,
                    transcriptText = texts.get(R.string.preview_transcript, "Good morning. It's sunny today with a high of 14°C. You have a design review scheduled at 10:00 AM. Are there any notes or items you'd like to prepare?"),
                )
            }
            // One setup screen as it looks (1 token, 2 pairing, 3 passcode, 4 done); "reset" or its
            // close button leaves it. Nothing is started: pairing waits for its button.
            "setup1", "setup2", "setup3", "setup4" -> _state.update { it.copy(setupOverrideStep = mode.last().digitToInt()) }
            "suspended" -> _state.update { it.copy(suspendedVmId = "preview") }
            // For a look at the offline mark; the next link event or "reset" puts the real state back.
            "offline" -> {
                if (previewLink == null) previewLink = _state.value.linkConnected
                _state.update { it.copy(linkConnected = false) }
            }
            "warning" -> _state.update { it.copy(errorSeverity = ErrorSeverity.NETWORK_WARNING, errorMessage = "preview") }
            // The card shows only with no standby notice, as it does while a phone plays music; the
            // gate itself is untouched, and "reset" shows the real connection again.
            "now_playing" -> _state.update { it.copy(phoneConnected = true) }
            "unsuspended" -> _state.update { if (it.suspendedVmId == "preview") it.copy(suspendedVmId = null) else it }
            // "side_chat": the same in a side chat, with its name.
            "conversation", "side_chat" -> _state.update {
                it.copy(
                    activeChatName = if (mode == "side_chat") previewSamples().chat else "",
                    callPhase = CallPhase.LISTENING,
                    transcriptText = previewSamples().run { "$USER_LINE$question\n\n$answer\n\n$USER_LINE$remark" },
                )
            }
            // The conversation as a video call before its picture comes; with "conversation" for the words.
            "video_call" -> {
                if (previewVideo == null) previewVideo = _state.value.videoCallEnabled
                _state.update { it.copy(videoCallEnabled = true, callPhase = CallPhase.SPEAKING) }
            }
            // A fixed time and a plain name for screenshots; "reset" shows the real ones again.
            "clock" -> {
                if (previewMuseName == null) previewMuseName = _state.value.museName
                _state.update { it.copy(previewTime = LocalDateTime.of(2026, 12, 12, 10, 8), museName = "Muse") }
            }
            "phone_ringing", "phone_calling", "phone_talking" -> {
                val face = CallSamples.face(mode, previewSamples())
                _state.update { if (it.callFace == null || it.callFace === previewFace) it.copy(callFace = face) else it }
                previewFace = face
            }
            "muse_calling", "muse_unclear" -> _state.update {
                it.copy(museCalling = true, museUnclear = mode == "muse_unclear", museCallTopic = previewSamples().topic)
            }
            "speaking-long" -> _state.update {
                it.copy(
                    callPhase = CallPhase.SPEAKING,
                    transcriptText = "${USER_LINE}今日の予定を教えて\n\n" +
                        "おはようございます。今日の東京は晴れで、最高気温は14度です。\n\n" +
                        "${USER_LINE}設計レビューの資料はどれが最新？\n\n" +
                        "10時からの設計レビューの資料は、昨日の夜に共有されたものが最新です。気になる点を3つまとめておきました。\n\n" +
                        "1つ目は画面遷移の数、2つ目はエラー時の表示、3つ目はリリース日程です。順番に説明しましょうか？",
                )
            }
            // The card after a conversation that did not open: an error of the server, or a side chat deleted in Muse.
            "call_failed" -> _state.update { it.copy(callFailure = CallFailure(CallFailure.Why.SERVER, status = 500)) }
            "chat_gone" -> _state.update { it.copy(callFailure = CallFailure(CallFailure.Why.CHAT_GONE, chat = previewSamples().chat)) }
            "thinking" -> _state.update { it.copy(callPhase = CallPhase.THINKING, transcriptText = "") }
            "connecting" -> _state.update { it.copy(callPhase = CallPhase.CONNECTING, transcriptText = "") }
            "listening" -> _state.update {
                it.copy(
                    callPhase = CallPhase.LISTENING,
                    transcriptText = "",
                    micRms = 1100,
                )
            }
            "pinned" -> _state.update { it.copy(pinnedNotice = "📰 朝のニュース 12/27(日) 晴れ 7℃/-3℃。朝は冷え込みます。年末の交通情報と、今日の主な出来事をまとめました。") }
            "unpin" -> _state.update { it.copy(pinnedNotice = notes.saved(it.pairedOwnerKey)) }
            "countdown" -> _state.update {
                it.copy(callPhase = CallPhase.LISTENING, transcriptText = "", micRms = 0, hangupSeconds = 5)
            }
            "reset" -> {
                room.hangUp("ui_preview")
                val face = previewFace.also { previewFace = null }
                val name = previewMuseName.also { previewMuseName = null }
                val video = previewVideo.also { previewVideo = null }
                val link = previewLink.also { previewLink = null }
                _state.update {
                    it.copy(
                        callFace = it.callFace.takeIf { now -> now !== face },
                        museName = name ?: it.museName,
                        videoCallEnabled = video ?: it.videoCallEnabled,
                        museCalling = false,
                        museUnclear = false,
                        museCallTopic = "",
                        activeChatName = "",
                        previewTime = null,
                        callPhase = CallPhase.IDLE,
                        hangupSeconds = 0,
                        transcriptText = "",
                        setupOverrideStep = null,
                        errorSeverity = ErrorSeverity.NONE,
                        errorMessage = "",
                        callFailure = null,
                        phoneConnected = room.phoneConnected,
                        // A link lost meanwhile does not come back with it: showSaved looks at the real one.
                        linkConnected = it.linkConnected || link == true,
                        suspendedVmId = it.suspendedVmId.takeIf { vm -> vm != "preview" },
                        pinnedNotice = notes.saved(it.pairedOwnerKey),
                    )
                }
                room.showSaved()
            }
        }
    }
}
