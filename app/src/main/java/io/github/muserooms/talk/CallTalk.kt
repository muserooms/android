package io.github.muserooms.talk

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.audio.LoudVoice
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.EndReason
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.files.VmFiles
import io.github.muserooms.link.EndCallSender
import io.github.muserooms.link.LinkCoordinator
import io.github.muserooms.link.OwnedControlSession
import io.github.muserooms.link.vmIdFor
import io.github.muserooms.muse.protocol.CallSilenceTimer
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.RealtimeCall
import io.github.muserooms.muse.protocol.VoiceCall
import io.github.muserooms.muse.protocol.VoicePcmSink
import io.github.muserooms.muse.protocol.VoicePcmSource
import io.github.muserooms.muse.rtc.VideoCall
import io.github.muserooms.muse.rtc.VideoH264Sink
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.pictures.ChatPictures
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The conversation of [request] from the connection to the last word: over the connection made ahead, or a fresh one. */
internal class CallTalk(
    private val request: CallRequest,
    /** The app's own scope: what is asked for in the talk goes on when the talk is over. */
    private val appScope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val calls: ActiveCall,
    private val links: LinkCoordinator,
    private val controlLink: () -> OwnedControlSession?,
    private val ends: EndCallSender,
    private val quick: QuickRequests,
    private val device: CallDevice,
    private val preRollBuffer: PreRollFrameBuffer,
    /** Pinged by the mic loop after each frame. */
    private val frameReady: ReceiveChannel<Unit>,
    private val words: Words,
    private val pictures: ChatPictures,
    private val newSessions: (CallRequest) -> FreshSessions,
    private val newCall: (CallSetup) -> RealtimeCall,
    private val resetVideo: () -> Unit,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) : Conversation.Talk {
    /** What the owner's words do besides the talk with Muse. */
    interface Words {
        /** The first words end the phone call that is held; true when they did. */
        fun endPhoneCall(said: String, callGen: Long): Boolean
        /** They ask for another chat; true when the conversation moves there. */
        fun changeChat(said: String): Boolean
        /** They answer a question on the screen (Muse reading something, a call to make); true when they did. */
        fun answerQuestion(said: String): Boolean
        /** The answer to Muse's call: yes, no, or null when they do not say which. */
        fun answerMuse(yes: Boolean?, callGen: Long)
        fun hangUp(reason: EndReason)
        /** A message of the chat came on the screen: the phone's notification of it is not needed. */
        fun messageShown()
    }

    /** The parts that stay the same when the connection is opened again. */
    private class Media(
        val source: VoicePcmSource,
        val sink: VoicePcmSink,
        val silenceTimer: CallSilenceTimer,
        val events: CallCoordinator,
        val video: Boolean,
    )

    private val callGen = request.gen
    private val ownerKey = request.ownerKey
    private val callStartMs = elapsedMs()
    private var speaker: CallDevice.Speaker? = null
    private var loudVoice: LoudVoice? = null
    private var voiceLinkStop: CompletableDeferred<Unit>? = null
    private var admissionSent = false

    override suspend fun run(scope: CoroutineScope): EndReason {
        val sessions = newSessions(request)
        ends.flush(ownerKey)
        if (!calls.isOn(callGen)) return EndReason.CANCELLED
        val media = openMedia() ?: return EndReason.FAILED

        val prewarmed = links.takePrewarmedVoiceLink(ownerKey, controlLink().vmIdFor(ownerKey))
        if (prewarmed == null) {
            return talkFresh(scope, sessions, allowCache = true, media) {
                Log.i(TAG, "startVoiceCall: fresh Noise transport ready in ${elapsedMs() - callStartMs}ms (video=${media.video})")
            }
        }
        voiceLinkStop = prewarmed.stopSignal
        Log.i(TAG, "startVoiceCall: fast-path prewarmed Noise session (${elapsedMs() - callStartMs}ms, video=${media.video})")
        return try {
            runOnSession(prewarmed.session, media)
        } catch (e: Exception) {
            e.throwIfStopped()
            if (admissionSent || !calls.isOn(callGen)) throw e
            Log.w(TAG, "Prewarmed transport failed before admission, reopening")
            calls.disconnect(callGen)
            voiceLinkStop?.complete(Unit)
            voiceLinkStop = null
            links.cachedVmTarget = null
            talkFresh(scope, sessions, allowCache = false, media)
        }
    }

    private suspend fun talkFresh(scope: CoroutineScope, sessions: FreshSessions, allowCache: Boolean, media: Media, onReady: () -> Unit = {}): EndReason {
        val fresh = sessions.open(scope, allowCache) ?: run {
            CallDiagnostics.note("call not connected")
            Log.i(TAG, "Call ended before Muse answered: ${_state.value.errorMessage.ifEmpty { "no reason shown" }}")
            return EndReason.FAILED
        }
        voiceLinkStop = fresh.second
        onReady()
        return runOnSession(fresh.first, media)
    }

    /** The speaker, the microphone and what follows the events; null when the call was hung up meanwhile. */
    private fun openMedia(): Media? {
        val created = device.openSpeaker()
        if (!calls.choose(callGen, on = { speaker = created }, off = { created.closer.close() })) return null
        // On a phone too: beside the chimes and the media the voice is quiet as it comes.
        val louder = device.louder(created.sink).also { loudVoice = it }

        val pcmSource = CallInput(preRollBuffer, frameReady) { calls.isOn(callGen) }
        val silenceTimer = silenceTimer()
        calls.silenceTimer = silenceTimer
        val events = events(silenceTimer)

        pictures.begin()
        resetVideo()
        return Media(pcmSource, louder, silenceTimer, events, request.video)
    }

    private fun silenceTimer(): CallSilenceTimer {
        val (firstMs, talkMs, questionMs) = SILENCE_WAITS[_state.value.silenceLength.coerceIn(0, 2)]
        return CallSilenceTimer(firstMs, talkMs, questionMs) { seconds ->
            if (calls.isOn(callGen)) {
                // While Muse's call waits for the answer, its own answer time rules: no countdown.
                val shown = if (_state.value.museCalling) 0 else seconds
                _state.update { if (calls.isOn(callGen)) it.copy(hangupSeconds = shown) else it }
                Log.i(TAG, "Silence countdown: $seconds")
            }
        }
    }

    private fun events(silenceTimer: CallSilenceTimer) = CallCoordinator(
        _state, { calls.isOn(callGen) }, silenceTimer,
        onEndWord = { appScope.launch { words.hangUp(EndReason.END_WORD) } },
        onQuickAction = { said -> words.endPhoneCall(said, callGen) || request.byWake && quick.take(said, request.startedAt, callGen, ownerKey) },
        onAnswer = words::answerQuestion,
        onPictureWords = pictures.full::take,
        onChatWords = words::changeChat,
        onTalk = { quick.showTalk(callGen) },
        onMoreSaid = { quick.moreSaid(callGen) },
        onMuseAnswer = { yes -> appScope.launch { if (calls.isOn(callGen)) words.answerMuse(yes, callGen) } },
    ) {
        // After the wake word the user may still be speaking: no sound, nothing cut.
        if (!request.byWake) {
            preRollBuffer.muteUntil(elapsedMs() + READY_CHIME_MUTE_MS)
            device.playReady()
        }
    }

    private suspend fun runOnSession(session: LinkSession, media: Media): EndReason {
        if (!calls.isOn(callGen)) return EndReason.CANCELLED
        val control = controlLink()
        check(control == null || control.ownerKey == ownerKey && control.session.vmId == session.vmId) {
            "Call aborted because connection target changed"
        }
        if (request.threadId == null && request.destination != null) {
            check(request.chats?.vmId == session.vmId) { "Call aborted because chat destination Muse changed" }
        }
        val call = newCall(CallSetup(
            session, request.pairing.nodeId, request.destination, media.video, request.opening == Opening.MuseFirst, media.silenceTimer, media.events,
            onCleanupFailed = { id, body -> ends.enqueue(ownerKey, session.vmId, id, body) },
        ))
        if (!calls.connect(callGen, call)) return EndReason.CANCELLED
        val work = MuseAtWork(request.destination, elapsedMs)
        val link = { controlLink()?.takeIf { it.ownerKey == ownerKey && it.session.vmId == session.vmId }?.session }
        val thread = CallThread(
            session = link,
            speaking = { _state.value.callPhase == CallPhase.SPEAKING },
            show = { m ->
                val talking = calls.isOn(callGen) && !_state.value.museCalling
                if (talking && m.media.isNotEmpty()) {
                    pictures.expect(m.media)
                    appScope.launch {
                        pictures.fetch(m.media) { path, max, dir, out -> VmFiles.on(link() ?: throw IOException("no link")).read(path, max, dir, out) }
                    }
                }
                (talking && media.events.onMessage(m)).also { if (it) words.messageShown() }
            },
            // By voice they come with the call.
            heard = if (media.video) media.events::onHeard else null,
            work = work,
            device = request.pairing.nodeId,
        )
        val following = appScope.launch {
            launch { work.hold(media.silenceTimer) }
            thread.follow(request.destination)
        }
        return try {
            EndReason.of(call.run(media.source, VoiceLevel.Tap(media.sink)))
        } finally {
            following.cancel()
            admissionSent = call.admissionSent
        }
    }

    override fun close() {
        voiceLinkStop?.complete(Unit)
        try {
            speaker?.closer?.close()
            loudVoice?.ended()
        } catch (_: Exception) {
        }
    }

    internal companion object {
        private const val TAG = "MuseRooms"
        private const val READY_CHIME_MUTE_MS = 190L

        /**
         * The longest a call runs (the official SDK uses 5 minutes). The silence timeout ends a quiet
         * call long before this; the limit only stops one that never goes quiet.
         */
        const val CALL_LIMIT_SEC = 1800.0

        /** Silence waits per length choice: before the first words, after talk, after a question. */
        private val SILENCE_WAITS = listOf(
            // The first wait stays above the 5 s countdown, or the countdown would show the moment a call opens.
            Triple(7_000L, 10_000L, 20_000L),
            Triple(7_000L, 15_000L, 30_000L),
            Triple(14_000L, 30_000L, 60_000L),
        )
    }
}

/** What a call with Muse is opened with. */
internal class CallSetup(
    val session: LinkSession,
    val deviceId: String,
    val threadId: String?,
    val video: Boolean,
    val greeting: Boolean,
    val silenceTimer: CallSilenceTimer,
    val events: CallCoordinator,
    /** Muse did not confirm the end of the call: its number and what to send again. */
    val onCleanupFailed: (String, ByteArray) -> Unit,
) {
    /** The SDK's call: with Muse's picture on [videoSink], or by voice only. */
    fun open(videoSink: VideoH264Sink): RealtimeCall = if (video) {
        VideoCall(
            session = session,
            deviceId = deviceId,
            videoSink = videoSink,
            threadId = threadId,
            halfDuplex = true,
            silenceTimer = silenceTimer,
            overallTimeoutSec = CallTalk.CALL_LIMIT_SEC,
            onRemoteCleanupFailed = onCleanupFailed,
            onEvent = events::onVideo,
        )
    } else {
        VoiceCall(
            holdMicDuringReply = true, // Room sounds between two sentences would cut Muse off.
            session = session,
            deviceId = deviceId,
            threadId = threadId,
            screen = true,
            halfDuplex = true,
            silenceTimer = silenceTimer,
            greeting = greeting,
            overallTimeoutSec = CallTalk.CALL_LIMIT_SEC,
            onRemoteCleanupFailed = onCleanupFailed,
            onEvent = events::onVoice,
        )
    }
}
