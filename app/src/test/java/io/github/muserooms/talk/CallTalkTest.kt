package io.github.muserooms.talk

import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.AppTexts
import io.github.muserooms.link.EndCallSender
import io.github.muserooms.link.LinkCoordinator
import io.github.muserooms.link.OpenSession
import io.github.muserooms.link.OwnedControlSession
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.RealtimeCall
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.VoicePcmSink
import io.github.muserooms.muse.protocol.VoicePcmSource
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
    private val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.CONNECTING, videoCallEnabled = true))
    private val calls = ActiveCall { 0L }
    private val wakeCalls = WakeCallGuard()
    private val device = FakeCallDevice(steps)
    private val links = LinkCoordinator(scope, { store }, { true }, { calls.active }, { true }, { MuseRoomsRuntime.buildDeviceDescription(it) })
    private val stopSignal = CompletableDeferred<Unit>()
    private val setups = mutableListOf<CallSetup>()
    private val call = FakeCall()
    private var openSession: suspend () -> Pair<LinkSession, CompletableDeferred<Unit>>? = { session() to stopSignal }
    private var control: OwnedControlSession? = null
    private val gen = calls.begin("owner") { true }

    private inner class FakeCall : RealtimeCall {
        override val admissionSent = true
        override suspend fun run(source: VoicePcmSource, sink: VoicePcmSink, preRoll: Boolean): String {
            assertSame(this, calls.session)
            steps += "call"
            return "remote_end"
        }
        override suspend fun bargeIn() = Unit
        override fun requestHangup(reason: String) = Unit
    }

    private fun session() = links.callSession(LinkCoordinator.CachedVmTarget("owner", "vm", "", "localhost", 0L), "gadget-123abc", store)

    private fun talk(greeting: Boolean = false, chats: ChatTargets = ChatTargets()) = CallTalk(
        CallRequest(gen, pairing, store, null, chats, byWake = false, greeting, answering = false, startedAt = 0L),
        scope, state, calls, links, { control },
        EndCallSender(scope, state, { store }, { null }, wakeCalls, AppTexts { null }, {}),
        QuickRequests(scope, state, calls, {}, { null }, { _, _, _ -> }, { 0L }),
        device, PreRollFrameBuffer(), Channel(),
        object : CallTalk.Words {
            override fun endPhoneCall(said: String, callGen: Long) = false
            override fun changeChat(said: String) = false
            override fun answerMuse(yes: Boolean?, callGen: Long) = Unit
            override fun hangUp(reason: String) = Unit
        },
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

    @Test fun museSpeaksFirstByVoiceOnly() = runBlocking {
        talk(greeting = true).run(this)
        assertFalse(setups.single().video)
        assertTrue(setups.single().greeting)
    }

    @Test fun hungUpBeforeTheSpeakerIsOpenItIsClosedAtOnce() = runBlocking {
        device.onOpenSpeaker = { calls.stop(gen) { true } }
        talk().run(this)
        assertEquals(listOf("open speaker", "close speaker"), steps)
    }

    @Test fun hungUpWhileItConnectsNoCallIsMade() = runBlocking {
        openSession = { calls.stop(gen) { true }; session() to stopSignal }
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

    @Test fun theChosenSideChatIsTheOneTalkedIn() = runBlocking {
        val id = "00000000-0000-4000-8000-000000000001"
        talk(chats = ChatTargets("Cooking", mapOf("Cooking" to id), "vm")).run(this)
        assertEquals(id, setups.single().threadId)
    }

    @Test fun whileMuseRingsTheAnswerIsHeardByVoiceOnly() = runBlocking {
        state.value = state.value.copy(museCalling = true)
        talk().run(this)
        assertFalse(setups.single().video)
    }
}
