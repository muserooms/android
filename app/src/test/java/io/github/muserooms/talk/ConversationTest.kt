package io.github.muserooms.talk

import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.LoudVoice
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.EndReason
import io.github.muserooms.command.noWidgets
import io.github.muserooms.link.EndCallSender
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.HttpStatusException
import io.github.muserooms.muse.protocol.RealtimeCall
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.VoicePcmSink
import io.github.muserooms.muse.protocol.VoicePcmSource
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.MusicOnce
import io.github.muserooms.talk.quick.QuickActions
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Writes down what the conversation does to the device, in order. */
internal class FakeCallDevice(private val steps: MutableList<String>) : CallDevice {
    class Sink : VoicePcmSink {
        override val queueCapacityBytes = 0
        override val queuedBytes = 0
        override fun write(pcm: ByteArray) = pcm.size
        override fun flush() = 0
    }

    var onOpenSpeaker = {}

    override fun startSoundMs() = 340L
    override fun playStart() { steps += "start sound" }
    override fun playReady() { steps += "ready sound" }
    override fun playEnd() { steps += "end sound" }
    override fun wakeDisplayAndBringToFront() { steps += "wake screen" }
    override fun keepAwake(): () -> Unit { steps += "awake"; return { steps += "let sleep" } }
    override fun louder(sink: VoicePcmSink) = LoudVoice(sink, CallVolume({ null }))
    override fun openSpeaker(): CallDevice.Speaker {
        steps += "open speaker"
        onOpenSpeaker()
        return CallDevice.Speaker(Sink()) { steps += "close speaker" }
    }
}

class ConversationTest {
    private val steps = mutableListOf<String>()
    private var now = 10_000L
    private val dir = Files.createTempDirectory("conversation").toFile()
    private val store = GadgetStateStore(dir)
    // Runs what is launched at once, up to its first wait.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val state = MutableStateFlow(MuseRoomsUiState())
    private val calls = ActiveCall { now }
    private val wakeCalls = WakeCallGuard()
    private val texts = AppTexts { null }
    private val room = FakeRoom()
    private var talk: suspend (CallRequest) -> Any = {}
    private val conversation = Conversation(
        scope, state, calls, { store }, room, FakeCallDevice(steps), PreRollFrameBuffer(), wakeCalls,
        QuickRequests(scope, QuickActions(), state, calls, {}, { null }, { _, _, _ -> }, MusicOnce(), FakePlayer(phone = false).state, noWidgets().widgets, { now }),
        EndCallSender(scope, state, { store }, { null }, wakeCalls, texts, {}),
        texts, resetVideo = {}, newTalk = { FakeTalk(it) }, elapsedMs = { now },
    )

    private val failures = mutableListOf<CallFailure>()

    private inner class FakeRoom : Conversation.Room {
        var onPhone = false
        var away = false
        var refusals = 0
        var whileSilencing = {}
        override fun ownerOnPhone() = onPhone
        override fun phoneAway() = away
        override fun refused() { refusals++ }
        override fun retryLink() { steps += "retry link" }
        override fun endRing() { steps += "end ring"; state.update { it.copy(museCalling = false) } }
        override fun silence() { steps += "silence"; whileSilencing() }
        override fun failed(request: CallRequest, failure: CallFailure) { failures += failure }
        override fun prepareNext(delayMs: Long) { steps += "next in $delayMs" }
    }

    private inner class FakeTalk(private val request: CallRequest) : Conversation.Talk {
        override suspend fun run(scope: CoroutineScope): EndReason { steps += "talk"; return talk(request) as? EndReason ?: EndReason.REMOTE_END }
        override fun close() { steps += "close" }
    }

    @Before fun ready() {
        store.saveNewPairing(SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc"))
        state.value = MuseRoomsUiState(isPaired = true, hasSdkToken = true, linkConnected = true, hasMicPermission = true,
            pairedOwnerKey = store.loadPairing()!!.pairingId)
    }

    @After fun clean() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test fun aTalkThatEndsByItselfRunsItsStepsInOrder() {
        assertTrue(conversation.start())
        assertEquals(listOf("end ring", "silence", "wake screen", "start sound", "awake", "talk", "close", "end sound", "next in 500", "let sleep"), steps)
        assertEquals(CallPhase.IDLE, state.value.callPhase)
        assertFalse(calls.active)
        // The next one waits a second.
        assertFalse(conversation.start())
        now += 1_000L
        assertTrue(conversation.start())
    }

    @Test fun afterTheWakeWordNoSoundCutsWhatIsSaid() {
        assertTrue(conversation.start(Opening.WakeWord(wakeCalls.generation)))
        assertFalse("start sound" in steps)
        assertFalse("it may be the answer to Muse's call", "end ring" in steps)
    }

    @Test fun aWakeWordHeardBeforeAChangeStartsNothing() {
        val heard = wakeCalls.generation
        wakeCalls.reset()
        assertFalse(conversation.start(Opening.WakeWord(heard)))
        assertFalse(calls.active)
        assertTrue(steps.isEmpty())
    }

    @Test fun hangingUpWhileItConnectsClosesItOnce() {
        val connected = CompletableDeferred<Unit>()
        talk = { connected.await() }
        assertTrue(conversation.start())
        assertEquals(CallPhase.CONNECTING, state.value.callPhase)
        steps.clear()

        conversation.hangUp()

        assertEquals(CallPhase.IDLE, state.value.callPhase)
        assertEquals(listOf("end sound", "close", "let sleep", "next in 700"), steps)
    }

    @Test fun movingToAnotherChatStaysOnTheScreenAndStartsAtOnce() {
        val connected = CompletableDeferred<Unit>()
        talk = { connected.await() }
        assertTrue(conversation.start())
        state.update { it.copy(callPhase = CallPhase.LISTENING, transcriptText = "words") }
        steps.clear()

        conversation.hangUp(EndReason.CHAT_SWITCH, chime = false, movingTo = "Cooking")

        assertEquals(CallPhase.CONNECTING, state.value.callPhase)
        assertEquals("Cooking", state.value.activeChatName)
        assertEquals("", state.value.transcriptText)
        assertEquals(listOf("close", "let sleep"), steps)
        assertFalse(calls.active)
        assertTrue(conversation.start())
        conversation.hangUp()
        assertEquals(CallPhase.IDLE, state.value.callPhase)
    }

    @Test fun hangingUpBeforeItIsShownStopsTheStart() {
        room.whileSilencing = { conversation.hangUp(EndReason.OWNER_SWITCHED) }
        assertFalse(conversation.start())
        assertFalse("talk" in steps)
        assertEquals(CallPhase.IDLE, state.value.callPhase)
    }

    @Test fun anOldTalkThatEndsLateLeavesTheNewOneAlone() {
        val stuck = CompletableDeferred<Unit>()
        talk = { withContext(NonCancellable) { stuck.await() } }
        assertTrue(conversation.start())
        conversation.hangUp()
        now += 2_000L
        // Still closing: held back.
        assertFalse(conversation.start())
        now += 6_000L
        talk = { CompletableDeferred<Unit>().await() }
        assertTrue(conversation.start())
        val second = calls.gen
        steps.clear()

        stuck.complete(Unit)

        assertTrue(calls.isOn(second))
        assertEquals(CallPhase.CONNECTING, state.value.callPhase)
        assertEquals(listOf("close", "let sleep"), steps)
    }

    @Test fun aHangUpForAnOldCallDoesNothing() {
        talk = { CompletableDeferred<Unit>().await() }
        assertTrue(conversation.start())
        steps.clear()
        conversation.hangUp(EndReason.QUICK_ACTION, expectedCall = calls.gen - 1)
        assertTrue(calls.active)
        assertTrue(steps.isEmpty())
    }

    @Test fun aFailureIsShownAndStaysAfterTheEnd() {
        talk = { throw IOException("gone") }
        assertTrue(conversation.start())
        assertEquals(listOf(CallFailure(CallFailure.Why.UNREACHABLE)), failures)
        assertEquals("Call error: gone", state.value.errorMessage)
        assertEquals(CallPhase.IDLE, state.value.callPhase)
        assertTrue("end sound" in steps)
    }

    @Test fun anErrorOfTheServerIsToldWithItsNumber() {
        talk = { throw HttpStatusException(500, ByteArray(0)) }
        assertTrue(conversation.start())
        assertEquals(listOf(CallFailure(CallFailure.Why.SERVER, status = 500)), failures)
    }

    @Test fun oneThatNeverOpenedOrBrokeOffIsAFailureToo() {
        assertTrue(conversation.start())
        now += 1_000L
        talk = { state.update { it.copy(callPhase = CallPhase.LISTENING) }; throw IOException("lost") }
        assertTrue(conversation.start())
        assertEquals(listOf(CallFailure.Why.UNREACHABLE, CallFailure.Why.BROKEN_OFF), failures.map { it.why })
    }

    @Test fun oneThatEndsOrIsHungUpIsNoFailure() {
        talk = { state.update { it.copy(callPhase = CallPhase.LISTENING) } }
        assertTrue(conversation.start())
        now += 1_000L
        talk = { CompletableDeferred<Unit>().await() }
        assertTrue(conversation.start())
        conversation.hangUp()
        assertTrue(failures.isEmpty())
    }

    @Test fun theNextStartTakesTheFailureAway() {
        state.update { it.copy(callFailure = CallFailure(CallFailure.Why.UNREACHABLE)) }
        talk = { CompletableDeferred<Unit>().await() }
        assertTrue(conversation.start())
        assertNull(state.value.callFailure)
    }

    @Test fun thePhoneComesFirstUnlessItsCallIsHeld() {
        room.onPhone = true
        assertFalse(conversation.start())
        assertEquals(1, room.refusals)
        assertTrue(conversation.start(Opening.InPhoneCall(wakeCalls.generation)))
        now += 1_000L
        room.away = true
        assertFalse(conversation.start(Opening.InPhoneCall(wakeCalls.generation)))
        assertEquals(2, room.refusals)
    }

    /** The phone found no conversation to end, and its card would stay hidden behind this one. */
    @Test fun aPhoneThatRingsInTheMomentOfTheStartStopsIt() {
        room.whileSilencing = { room.onPhone = true }
        assertFalse(conversation.start())
        assertEquals(CallPhase.IDLE, state.value.callPhase)
        assertFalse(calls.active)
        assertFalse("talk" in steps)
        room.onPhone = false
    }

    @Test fun withoutTheMicrophoneItIsRefusedUntilItIsGranted() {
        state.value = state.value.copy(hasMicPermission = false)
        assertFalse(conversation.start())
        assertEquals(1, room.refusals)
        // A warning would keep the next tap from reaching here.
        assertEquals(ErrorSeverity.NONE, state.value.errorSeverity)
        state.value = state.value.copy(hasMicPermission = true)
        assertTrue(conversation.start())
    }

    @Test fun insideAPhoneCallItIsByVoiceAlsoWithVideoOn() {
        state.update { it.copy(videoCallEnabled = true) }
        talk = { CompletableDeferred<Unit>().await() }
        assertTrue(conversation.start(Opening.InPhoneCall(wakeCalls.generation)))
        assertFalse(state.value.talkHasVideo)
        conversation.hangUp()
        now += 1_000L
        assertTrue(conversation.start())
        assertTrue("outside one the setting counts", state.value.talkHasVideo)
    }

    @Test fun withoutTheLinkItTriesAgainOnlyWithANetwork() {
        state.update { it.copy(linkConnected = false) }
        assertFalse(conversation.start())
        assertEquals(listOf("retry link"), steps)
        state.update { it.copy(networkUp = false) }
        assertFalse(conversation.start())
        assertEquals(listOf("retry link"), steps)
    }

    /** A conversation asks for the VM to be woken and tries twice, so it may open all the same. */
    @Test fun aVmThatDoesNotAnswerIsNoReasonToRefuse() {
        state.update { it.copy(linkConnected = false, vmUnreachable = true) }
        assertTrue(conversation.start())
        assertEquals(0, room.refusals)
    }

    @Test fun aTapEndsMusesRingAndTheWakeWordKeepsIt() {
        state.update { it.copy(museCalling = true) }
        conversation.start(Opening.WakeWord(wakeCalls.generation))
        assertTrue(state.value.museCalling)
        now += 1_000L
        conversation.start(Opening.Answer)
        assertTrue(state.value.museCalling)
        now += 1_000L
        conversation.start()
        assertFalse(state.value.museCalling)
    }

    private inner class FakeCall : RealtimeCall {
        override val admissionSent = true
        override suspend fun run(source: VoicePcmSource, sink: VoicePcmSink, preRoll: Boolean) = "remote_end"
        override suspend fun bargeIn() { steps += "barge in"; throw IOException("gone") }
        override fun requestHangup(reason: String) { steps += "asks to end: $reason" }
    }

    @Test fun aTalkWithMuseOnTheLineIsAskedToEndNotCutOff() {
        val over = CompletableDeferred<Unit>()
        talk = { calls.connect(it.gen, FakeCall()); over.await() }
        assertTrue(conversation.start())
        steps.clear()
        conversation.hangUp(EndReason.END_WORD)
        // Muse has yet to hear of it: the connection stays until she has.
        assertEquals(listOf("end sound", "asks to end: end_word", "next in 700"), steps)
        assertEquals(CallPhase.IDLE, state.value.callPhase)
        over.complete(Unit)
        assertEquals(listOf("close", "let sleep"), steps.drop(3))
    }

    /** The lines about conversations since [mark] was written. */
    private fun logged(mark: String) = CallDiagnostics.snapshot().map { it.substringAfter(" ") }.takeLastWhile { it != mark }.filter { it.startsWith("call ") }

    /** One line for its start and one for its end, whoever ended it and however far it came. */
    @Test fun eachTalkEndsWithOneReasonInTheLog() {
        fun ends(how: () -> Unit): List<String> {
            CallDiagnostics.note("here")
            assertTrue(conversation.start())
            how()
            state.update { it.copy(postHangupGuardUntilElapsedMs = 0L) }
            return logged("here")
        }
        talk = { EndReason.IDLE_TIMEOUT }
        assertEquals(listOf("call manual", "call idle_timeout"), ends {})
        talk = { throw IOException("gone") }
        assertEquals(listOf("call manual", "call failed"), ends {})
        // Before Muse was reached there is nobody to tell, and the work is cut off.
        talk = { CompletableDeferred<Unit>().await() }
        assertEquals(listOf("call manual", "call owner_switched"), ends { conversation.hangUp(EndReason.OWNER_SWITCHED) })
        // With Muse on the line the end comes when she has heard of it. That she could not be told changes no reason.
        val told = CompletableDeferred<Unit>()
        talk = { calls.connect(it.gen, FakeCall()); told.await(); throw IOException("gone") }
        assertEquals(listOf("call manual", "call end_word"), ends { conversation.hangUp(EndReason.END_WORD); told.complete(Unit) })
    }

    @Test fun speakingOverMuseThatFailsDoesNotEndTheTalk() {
        conversation.bargeIn()
        assertTrue(steps.isEmpty())
        talk = { calls.connect(it.gen, FakeCall()); CompletableDeferred<Unit>().await() }
        assertTrue(conversation.start())
        conversation.bargeIn()
        assertEquals("barge in", steps.last())
        assertTrue(calls.active)
        assertEquals("", state.value.errorMessage)
    }

    @Test fun aTalkThatTakesTooLongToOpenIsAFailure() = runBlocking {
        talk = { withTimeout(1L) { CompletableDeferred<Unit>().await() } }
        assertTrue(conversation.start())
        scope.coroutineContext.job.children.toList().joinAll()
        assertEquals(1, failures.size)
        assertEquals("Call processing timed out", state.value.errorMessage)
        assertFalse(calls.active)
        assertEquals("let sleep", steps.last())
    }

    @Test fun withoutAPairingOrAMicrophoneTheScreenSaysWhatIsMissing() {
        state.update { it.copy(hasMicPermission = false) }
        assertFalse(conversation.start())
        assertEquals("Microphone permission is not granted", state.value.errorMessage)
        store.unpair()
        assertFalse(conversation.start())
        assertEquals(2, state.value.setupOverrideStep)
        assertTrue(steps.isEmpty())
    }

    /** The captions open at once for what Muse began. */
    @Test fun theScreenKnowsWhenMuseSpeaksFirst() {
        talk = { CompletableDeferred<Unit>().await() }
        for ((opening, first) in listOf(Opening.MuseFirst to true, Opening.Tap() to false)) {
            assertTrue(conversation.start(opening))
            assertEquals(first, state.value.museCallTalk)
            conversation.hangUp()
            state.update { it.copy(postHangupGuardUntilElapsedMs = 0L) }
        }
    }

    /** An admin command names one; it needs no list of them. */
    @Test fun aChatThatIsNamedOpensWithoutTheList() {
        state.update { it.copy(chats = null) }
        assertFalse(conversation.start())
        var opened: String? = null
        talk = { opened = it.destination; CompletableDeferred<Unit>().await() }
        assertFalse(conversation.start(Opening.Tap(" ")))
        assertTrue(conversation.start(Opening.Tap("cooking")))
        assertEquals("cooking", opened)
    }

    @Test fun aTalkThatMuseBeganIsByVoiceAlsoWithCallModeOnVideo() {
        fun video(opening: Opening = Opening.Tap(), ringing: Boolean = false): Boolean {
            state.update { it.copy(videoCallEnabled = true, museCalling = ringing) }
            var asked: Boolean? = null
            talk = { asked = it.video; CompletableDeferred<Unit>().await() }
            assertTrue(conversation.start(opening))
            assertEquals("the screen shows what it is", asked, state.value.talkHasVideo)
            conversation.hangUp()
            state.update { it.copy(postHangupGuardUntilElapsedMs = 0L) }
            return asked!!
        }
        assertTrue(video())
        assertFalse(video(Opening.MuseFirst))
        assertFalse(video(Opening.Answer, ringing = true))
        assertTrue(video())
    }
}
