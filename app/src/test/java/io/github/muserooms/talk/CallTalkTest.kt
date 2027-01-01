package io.github.muserooms.talk

import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.EndReason
import io.github.muserooms.command.noWidgets
import io.github.muserooms.link.EndCallSender
import io.github.muserooms.link.FakeMuse
import io.github.muserooms.link.LinkCoordinator
import io.github.muserooms.link.OpenSession
import io.github.muserooms.link.OwnedControlSession
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.RealtimeCall
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.VoiceCallEvent
import io.github.muserooms.muse.protocol.VoicePcmSink
import io.github.muserooms.muse.protocol.VoicePcmSource
import io.github.muserooms.muse.rtc.VideoCall
import io.github.muserooms.muse.rtc.VideoCallEvent
import io.github.muserooms.muse.rtc.VideoH264Sink
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.partPictures
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.talk.quick.MusicOnce
import io.github.muserooms.talk.quick.QuickActions
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class CallTalkTest {
    private val steps = mutableListOf<String>()
    private val dir = Files.createTempDirectory("call-talk").toFile()
    private val store = GadgetStateStore(dir)
    private val pairing = SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc", pairingId = "owner")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.CONNECTING))
    private val calls = ActiveCall { 0L }
    private val wakeCalls = WakeCallGuard()
    private val device = FakeCallDevice(steps)
    private val links = LinkCoordinator(scope, { store }, { true }, { calls.active }, { true }, { MuseRoomsRuntime.buildDeviceDescription(it) })
    private val stopSignal = CompletableDeferred<Unit>()
    private val setups = mutableListOf<CallSetup>()
    private val call = FakeCall()
    private val pictures = ChatPictures()
    private var shown = 0
    private val asked = mutableListOf<String>()
    private var whileTalking = {}
    private var openSession: suspend () -> Pair<LinkSession, CompletableDeferred<Unit>>? = { session() to stopSignal }
    private var control: OwnedControlSession? = null
    private val ends = EndCallSender(scope, state, { store }, { null }, wakeCalls, AppTexts { null }, {})
    private val gen = calls.begin("owner") { true }

    private inner class FakeCall : RealtimeCall {
        override var admissionSent = true
        override suspend fun run(source: VoicePcmSource, sink: VoicePcmSink, preRoll: Boolean): String {
            assertSame(this, calls.session)
            steps += "call"
            whileTalking()
            return "remote_end"
        }
        override suspend fun bargeIn() = Unit
        override fun requestHangup(reason: String) = Unit
    }

    private fun session() = links.callSession(LinkCoordinator.CachedVmTarget("owner", "vm", "", "localhost", 0L), "gadget-123abc", store)

    private fun talk(greeting: Boolean = false, chats: ChatTargets = ChatTargets(), byWake: Boolean = false) = CallTalk(
        CallRequest(gen, pairing, store, if (greeting) Opening.MuseFirst else if (byWake) Opening.WakeWord(0L) else Opening.Tap(), chats, startedAt = 0L, video = !greeting),
        scope, state, calls, links, { control },
        ends,
        QuickRequests(scope, QuickActions(), state, calls, {}, { null }, { _, _, _ -> }, MusicOnce(), FakePlayer(phone = false).state, noWidgets().widgets, { 0L }),
        device, PreRollFrameBuffer(), Channel(),
        object : CallTalk.Words {
            override fun endPhoneCall(said: String, callGen: Long) = false
            override fun changeChat(said: String) = false
            override fun answerMuse(yes: Boolean?, callGen: Long) = Unit
            override fun hangUp(reason: EndReason) { steps += "hang up ${reason.code}" }
            override fun answerQuestion(said: String) = false.also { asked += said }
            override fun messageShown() { shown++ }
        },
        pictures,
        newSessions = { FreshSessions { _, _ -> steps += "connect"; openSession() } },
        newCall = { setups += it; call }, resetVideo = {}, elapsedMs = { 0L },
    )

    @After fun clean() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test fun itOpensTheSpeakerThenConnectsThenTalks() = runBlocking {
        val talk = talk()
        talk.run(this)
        assertEquals(listOf("open speaker", "connect", "call"), steps)
        assertTrue(setups.single().video)
        assertFalse(stopSignal.isCompleted)
        talk.close()
        assertTrue(stopSignal.isCompleted)
        assertEquals("close speaker", steps.last())
    }

    /** With and without video the words come by other ways. */
    @Test fun whatTheOwnerSaysIsTriedAsAnAnswerToTheQuestionOnTheScreen() = runBlocking {
        whileTalking = {
            state.value = state.value.copy(callPhase = CallPhase.LISTENING)
            setups.single().events.onVoice(VoiceCallEvent.UserTranscript("1", "いいよ"))
            setups.single().events.onHeard(ThreadMessages.Heard("だめ", here = true), fromStart = true)
        }
        talk().run(this)
        assertEquals(listOf("いいよ", "だめ"), asked)
    }

    @Test fun museSpeaksFirstByVoiceOnly() = runBlocking {
        talk(greeting = true).run(this)
        assertFalse(setups.single().video)
        assertTrue(setups.single().greeting)
    }

    @Test fun hungUpBeforeTheSpeakerIsOpenItIsClosedAtOnce() = runBlocking {
        device.onOpenSpeaker = { calls.stop(gen, EndReason.USER_HANGUP) { true } }
        talk().run(this)
        assertEquals(listOf("open speaker", "close speaker"), steps)
    }

    @Test fun hungUpWhileItConnectsNoCallIsMade() = runBlocking {
        openSession = { calls.stop(gen, EndReason.USER_HANGUP) { true }; session() to stopSignal }
        val talk = talk()
        talk.run(this)
        assertTrue(setups.isEmpty())
        talk.close()
        assertTrue(stopSignal.isCompleted)
        assertEquals(listOf("open speaker", "connect", "close speaker"), steps)
    }

    @Test fun withoutAConnectionItEndsQuietly() = runBlocking {
        openSession = { null }
        talk().run(this)
        assertTrue(setups.isEmpty())
        assertNull(calls.session)
    }

    /** A connection made ahead of the call, as the app keeps one between two. */
    private fun madeAhead(): CompletableDeferred<Unit> {
        val target = links.cacheVmTarget("owner", "vm", "", "localhost")
        val stop = CompletableDeferred<Unit>()
        LinkCoordinator::class.java.getDeclaredField("prewarmedVoiceLink").apply { isAccessible = true }
            .set(links, LinkCoordinator.PrewarmedVoiceLink(target, OpenSession().session, stop, Job(), 0L))
        return stop
    }

    @Test fun theConnectionMadeAheadIsTakenWithoutANewOne() = runBlocking {
        val ahead = madeAhead()
        val talk = talk()
        talk.run(this)
        assertEquals(listOf("open speaker", "call"), steps)
        assertFalse(ahead.isCompleted)
        talk.close()
        assertTrue(ahead.isCompleted)
    }

    @Test fun oneMadeAheadThatFailsIsReplacedByAFreshOne() = runBlocking {
        val ahead = madeAhead()
        call.admissionSent = false
        whileTalking = { if ("connect" !in steps) throw IOException("gone") }
        talk().run(this)
        assertEquals(listOf("open speaker", "call", "connect", "call"), steps)
        assertTrue(ahead.isCompleted)
        assertNull("looked up anew", links.cachedVmTarget)
        assertFalse(stopSignal.isCompleted)
    }

    /** A second one could open the same conversation twice. */
    @Test fun afterMuseWasAskedInNoSecondCallIsMade() {
        madeAhead()
        whileTalking = { throw IOException("gone") }
        assertThrows(IOException::class.java) { runBlocking { talk().run(this) } }
        assertEquals(listOf("open speaker", "call"), steps)
    }

    @Test fun hungUpWhileTheOneMadeAheadFailsNoOtherIsMade() {
        madeAhead()
        call.admissionSent = false
        whileTalking = { calls.stop(gen, EndReason.USER_HANGUP) { true }; throw IOException("gone") }
        assertThrows(IOException::class.java) { runBlocking { talk().run(this) } }
        assertEquals(listOf("open speaker", "call"), steps)
    }

    @Test fun theSilenceIsCountedDownOnTheScreen() = runBlocking<Unit> {
        whileTalking = {
            val timer = setups.single().silenceTimer
            timer.expired(busy = false, nowMs = 0)
            assertEquals(0, state.value.hangupSeconds)
            timer.expired(busy = false, nowMs = 3_000)
            assertEquals(4, state.value.hangupSeconds)
            timer.expired(busy = true, nowMs = 3_500)
            assertEquals(0, state.value.hangupSeconds)
        }
        talk().run(this)
    }

    /** It has an answer time of its own. */
    @Test fun whileMusesCallWaitsNoCountdownShows() = runBlocking<Unit> {
        state.value = state.value.copy(museCalling = true)
        whileTalking = {
            val timer = setups.single().silenceTimer
            timer.expired(busy = false, nowMs = 0)
            timer.expired(busy = false, nowMs = 3_000)
            assertEquals(0, state.value.hangupSeconds)
        }
        talk().run(this)
    }

    @Test fun aChimeSaysThatMuseHears() = runBlocking {
        whileTalking = { setups.single().events.onVideo(VideoCallEvent.Connected("p2p")) }
        talk().run(this)
        assertEquals("ready sound", steps.last())
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
    }

    /** The owner may still be speaking. */
    @Test fun afterTheWakeWordThereIsNoChime() = runBlocking {
        whileTalking = { setups.single().events.onVideo(VideoCallEvent.Connected("p2p")) }
        talk(byWake = true).run(this)
        assertFalse("ready sound" in steps)
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
    }

    @Test fun anEndWordHangsUp() = runBlocking {
        whileTalking = { setups.single().events.onHeard(ThreadMessages.Heard("バイバイ", here = false), fromStart = true) }
        talk().run(this)
        assertEquals("hang up end_word", steps.last())
    }

    @Test fun anEndMuseDidNotConfirmIsKeptToSendAgain() = runBlocking {
        store.saveNewPairing(pairing)
        val talk = talk()
        talk.run(this)
        assertFalse(ends.hasPending("owner"))
        setups.single().onCleanupFailed("call", ByteArray(0))
        assertTrue(ends.hasPending("owner"))
    }

    @Test fun itIsACallWithPictureOrByVoiceAsAsked() = runBlocking {
        talk().run(this)
        talk(greeting = true).run(this)
        val picture = object : VideoH264Sink {
            override fun writeUnit(accessUnit: ByteArray, size: Pair<Int, Int>?) = Unit
            override val needsKeyframe = false
        }
        assertEquals(listOf(true, false), setups.map { it.open(picture) is VideoCall })
    }

    private fun refuses(talk: CallTalk) {
        assertTrue(runCatching { runBlocking { talk.run(this) } }.exceptionOrNull() is IllegalStateException)
        assertTrue("nothing was said to her", setups.isEmpty())
        assertNull(calls.session)
        talk.close()
        assertTrue(stopSignal.isCompleted)
        assertEquals("close speaker", steps.last())
    }

    /** The control link moved to another Muse, or another owner, while the voice was still connecting. */
    @Test fun itDoesNotTalkToAnotherMuseThanTheLinkLeadsTo() {
        control = OwnedControlSession("owner", OpenSession("another-vm").session, 1)
        refuses(talk())
    }

    @Test fun itDoesNotTalkForAnotherOwnerThanTheLinks() {
        control = OwnedControlSession("next-owner", OpenSession().session, 1)
        refuses(talk())
    }

    @Test fun aSideChatOfAnotherMuseIsNotOpened() {
        val chats = mapOf("Cooking" to "00000000-0000-4000-8000-000000000001")
        refuses(talk(chats = ChatTargets("Cooking", chats, "another-vm")))
    }

    /** A Muse that puts two pictures in the chat of the conversation, and has the files of those in [files]. */
    private fun withPictures(files: Map<String, String>, test: (FakeMuse) -> Unit) = FakeMuse { asked ->
        if (asked.path == "/chat/subscribe") FakeMuse.Reply(200, """{"type":"event","event":"delta.presentation","payload":{"id":"p","kind":"image","data":{"images":[""" +
            """{"path":"vm://workspace/a.png","mime":"image/png"},{"path":"vm://workspace/b.png","mime":"image/png"}]}}}""" + "\n")
        else files[asked.path]?.let { FakeMuse.Reply(200, it) } ?: FakeMuse.Reply(404, "")
    }.use { muse ->
        pictures.load(File(dir, "pictures"))
        control = OwnedControlSession("owner", muse.session, 1)
        test(muse)
    }
    private val both = mapOf("/fs/raw/workspace/a.png" to "a cat", "/fs/raw/workspace/b.png" to "a dog")
    private fun until(what: String, so: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000L
        while (!so()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(5) }
    }

    /** From Muse's chat over the link to the captions, and by the owner's words to the whole screen. */
    @Test fun picturesMuseSendsInTheTalkComeWithTheirFiles() = withPictures(both) {
        whileTalking = {
            until("both files") { pictures.files.value.values.count { it != null } == 2 }
            assertEquals(listOf("p-0", "p-1"), partPictures(state.value.transcriptText).second)
            setups.single().events.onHeard(ThreadMessages.Heard("画像を拡大して", here = true), fromStart = true)
            assertEquals("p-0", pictures.full.look.value.shown?.id)
        }
        runBlocking { talk().run(this) }
        assertEquals(listOf("a cat", "a dog"), listOf("p-0", "p-1").map { pictures.files.value[it]?.readText() })
        assertEquals("the phone's notification of them is not needed", 1, shown)
    }

    /** Nobody has said yes to her call: nothing of the chat shows in the room yet. */
    @Test fun whileMusesCallWaitsHerPicturesDoNotShow() = withPictures(both) { muse ->
        state.value = state.value.copy(museCalling = true)
        whileTalking = {
            until("the chat was read") { muse.asked.isNotEmpty() }
            Thread.sleep(100)
        }
        runBlocking { talk().run(this) }
        assertEquals("", state.value.transcriptText)
        assertTrue(pictures.full.look.value.all.isEmpty())
        assertEquals("no file is fetched", setOf("/chat/subscribe"), muse.asked.map { it.path }.toSet())
        assertEquals(0, shown)
    }

    @Test fun theChosenSideChatIsTheOneTalkedIn() = runBlocking {
        val id = "00000000-0000-4000-8000-000000000001"
        talk(chats = ChatTargets("Cooking", mapOf("Cooking" to id), "vm")).run(this)
        assertEquals(id, setups.single().threadId)
    }
}
