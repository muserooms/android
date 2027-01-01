package io.github.muserooms.talk

import io.github.muserooms.base.AppTexts
import io.github.muserooms.link.LinkCoordinator
import io.github.muserooms.link.OpenSession
import io.github.muserooms.link.OwnedControlSession
import io.github.muserooms.link.testPairing
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.MuseVmEntry
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** How a conversation reaches Muse's VM when no connection waits for it. Nothing here leaves this machine. */
class VmSessionsTest {
    @get:Rule val temp = TemporaryFolder()
    /** Takes connections and never says a word, as a VM that is still starting. */
    private val silent = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val taken = CopyOnWriteArrayList<Socket>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store by lazy { GadgetStateStore(temp.root) }
    private val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.CONNECTING))
    private val calls = ActiveCall { 0L }
    private val gen = calls.begin("owner") { true }
    private val links by lazy { LinkCoordinator(scope, { store }, { true }, { true }, { true }, { MuseRoomsRuntime.buildDeviceDescription(it) }) }
    /** The same, with what the test makes of each try in place of a connection. */
    private fun triesGive(vararg tries: () -> LinkSession): LinkCoordinator {
        val left = ArrayDeque(tries.toList())
        return LinkCoordinator(scope, { store }, { true }, { true }, { true }, { MuseRoomsRuntime.buildDeviceDescription(it) }, newSession = { _, _, _ -> left.removeFirst()() })
    }
    private val woken = CopyOnWriteArrayList<String>()
    private var linkRetries = 0
    private val lookups = mutableListOf<String>()
    private var answer: Pair<List<MuseVmEntry>, Int?> = listOf(MuseVmEntry("", "new token", "Muse", "vm", true)) to 200
    private var refreshed = 0
    private var refresh = { false }
    private var control: OwnedControlSession? = null
    private var whileWaiting = {}
    private var whileAsking = {}

    @Before fun start() {
        store.saveNewPairing(testPairing("owner"))
        thread(isDaemon = true) { runCatching { while (true) taken += silent.accept() } }
    }

    @After fun stop() {
        scope.cancel()
        silent.close()
        taken.forEach { it.close() }
    }

    private fun sessions(online: Boolean = true, handshakeMs: Long = 300L, links: LinkCoordinator = this.links) = VmSessions(
        CallRequest(gen, testPairing("owner"), store, null, null, byWake = false, greeting = false, answering = false, startedAt = 0L, video = false),
        state, calls, links, { control }, AppTexts { null }, { online }, refreshToken = { refreshed++; refresh() }, retryLink = { linkRetries++ },
        handshakeMs = handshakeMs, pause = { whileWaiting() }, fetchVms = { token, _ -> lookups += token; whileAsking(); answer }, wakeVm = { woken += it },
    )

    private fun knowVm() = links.cacheVmTarget("owner", "vm", "old token", "127.0.0.1:${silent.localPort}")

    /** The time limit of the first try is no reason to give up: the VM may just be starting. */
    @Test fun aVmThatDoesNotAnswerIsLookedUpAgainAndTriedOnceMore() = runBlocking {
        knowVm()
        var shown: CallPhase? = null
        whileWaiting = { shown = state.value.callPhase }
        assertNull(sessions().open(scope, allowCache = true))
        assertEquals(CallPhase.WAKING_VM, shown)
        assertEquals(listOf("access"), lookups)
        assertEquals("new token", links.cachedVmTarget?.vmAuthToken)
        assertEquals("the second try", 2, taken.size)
        assertEquals("Timed out connecting to Muse VM. Please try again shortly.", state.value.errorMessage)
    }

    /** A server that turns every connection away with [status], as Muse's does while the VM sleeps (502) or for a bad token (403). */
    private fun refusing(status: Int): () -> LinkSession {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            server.use {
                it.accept().use { s ->
                    val lines = s.getInputStream().bufferedReader()
                    while (lines.readLine().orEmpty().isNotEmpty()) Unit
                    s.getOutputStream().write("HTTP/1.1 $status No\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            }
        }
        return { LinkSession("", "vm", "token", MuseRoomsRuntime.buildDeviceDescription("test"), noiseUrlOverride = "ws://127.0.0.1:${server.localPort}/") }
    }
    /** The handshake is done; it stays open, for the server never says a word. */
    private val opens = { OpenSession(noiseUrl = "ws://127.0.0.1:${silent.localPort}/").session }

    @Test fun aSleepingVmIsWokenAndTheSecondTryIsTheConversation() = runBlocking {
        val links = triesGive(refusing(502), opens)
        links.cacheVmTarget("owner", "vm", "old token", "localhost")
        val opened = sessions(handshakeMs = 10_000L, links = links).open(scope, allowCache = true)
        assertTrue(opened!!.first.isReadyAndOpen)
        assertEquals(listOf("vm"), woken)
        assertEquals(CallPhase.WAKING_VM, state.value.callPhase)
        assertEquals("the link for commands follows at once", 1, linkRetries)
        assertEquals("", state.value.errorMessage)
    }

    @Test fun onlyASleepingVmIsWoken() = runBlocking {
        val links = triesGive(refusing(403), opens)
        links.cacheVmTarget("owner", "vm", "old token", "localhost")
        control = OwnedControlSession("owner", OpenSession().session, 1)
        assertTrue(sessions(handshakeMs = 10_000L, links = links).open(scope, allowCache = true)!!.first.isReadyAndOpen)
        assertEquals(emptyList<String>(), woken)
        assertEquals("the link for commands is there", 0, linkRetries)
    }

    /** Nobody would use the connection: it must not stay open behind the next conversation. */
    @Test fun hungUpAsItOpensTheConnectionIsGivenUp() = runBlocking {
        val links = triesGive({ calls.finish(gen); opens() })
        links.cacheVmTarget("owner", "vm", "old token", "localhost")
        assertNull(sessions(links = links).open(scope, allowCache = true))
        assertEquals(0, linkRetries)
        assertEquals("", state.value.errorMessage)
    }

    @Test fun hungUpMeanwhileThereIsNoSecondTry() = runBlocking {
        knowVm()
        whileWaiting = { calls.finish(gen) }
        assertNull(sessions().open(scope, allowCache = true))
        assertTrue(lookups.isEmpty())
        assertEquals("", state.value.errorMessage)
    }

    /** The end of the call comes while the server is asked, at each of the places it is asked. */
    @Test fun hungUpWhileTheServerIsAskedNothingIsConnectedOrSaid() = runBlocking {
        whileAsking = { calls.finish(gen) }
        for (said in listOf(answer, emptyList<MuseVmEntry>() to 503, emptyList<MuseVmEntry>() to 401)) {
            answer = said
            assertNull(sessions().open(scope, allowCache = false))
        }
        assertEquals("the token is not refreshed for a call that is over", 0, refreshed)
        assertNull(links.cachedVmTarget)
        assertEquals("", state.value.errorMessage)
    }

    @Test fun hungUpWhileTheTokenIsRefreshedItIsNotAskedAgain() = runBlocking {
        answer = emptyList<MuseVmEntry>() to 401
        refresh = { calls.finish(gen); false }
        assertNull(sessions().open(scope, allowCache = false))
        assertEquals(listOf("access"), lookups)
        assertEquals("", state.value.errorMessage)
    }

    /** While the VM starts the device is paired with someone else: their token must not open the last owner's VM. */
    @Test fun anotherOwnerWhileTheVmStartsEndsIt() = runBlocking {
        knowVm()
        whileWaiting = { store.unpair(); store.saveNewPairing(testPairing("next-owner")) }
        assertNull(sessions().open(scope, allowCache = true))
        assertTrue(lookups.isEmpty())
        assertEquals("only the first try", 1, taken.size)
    }

    @Test fun beingStoppedEndsItWithoutAWord() = runBlocking {
        knowVm()
        var ended = false
        val job = launch(Dispatchers.IO) { sessions(handshakeMs = 60_000L).open(scope, allowCache = true); ended = true }
        while (taken.isEmpty()) delay(5)
        job.cancelAndJoin()
        assertTrue(!ended && lookups.isEmpty())
        assertEquals("", state.value.errorMessage)
    }

    @Test fun aTokenThatCannotBeRefreshedIsSaid() = runBlocking {
        answer = emptyList<MuseVmEntry>() to 401
        assertNull(sessions().open(scope, allowCache = false))
        assertEquals(1, refreshed)
        assertEquals("Could not refresh token. Please try again shortly.", state.value.errorMessage)
    }

    @Test fun aRefreshedTokenAsksAgainWithTheNewOne() = runBlocking {
        answer = emptyList<MuseVmEntry>() to 401
        refresh = {
            store.saveNewPairing(testPairing("owner").copy(accessToken = "fresh"))
            answer = emptyList<MuseVmEntry>() to 503
            true
        }
        assertNull(sessions().open(scope, allowCache = false))
        assertEquals(listOf("access", "fresh"), lookups)
        assertEquals("Could not fetch Muse VMs (HTTP 503)", state.value.errorMessage)
    }

    /** Between the two another owner was paired: their token is not used for this call. */
    @Test fun anotherOwnersTokenIsNotUsed() = runBlocking {
        answer = emptyList<MuseVmEntry>() to 401
        refresh = { store.unpair(); store.saveNewPairing(testPairing("next-owner")); true }
        assertNull(sessions().open(scope, allowCache = false))
        assertEquals(listOf("access"), lookups)
        assertEquals("", state.value.errorMessage)
    }

    @Test fun aMuseWithoutANumberCannotBeReached() = runBlocking {
        answer = listOf(MuseVmEntry("", "token", "Muse", "", true)) to 200
        assertNull(sessions().open(scope, allowCache = false))
        assertEquals("Could not resolve target Muse VM ID", state.value.errorMessage)
    }

    /** What the owner sees and what they talk to must be the same Muse. */
    @Test fun itIsTheMuseTheLinkLeadsToOrNone() {
        control = OwnedControlSession("owner", OpenSession("another-vm").session, 1)
        assertTrue(runCatching { runBlocking { sessions().open(scope, allowCache = false) } }.isFailure)
        assertNull(links.cachedVmTarget)
    }

    @Test fun withoutAnAnswerItSaysWhatIsWrong() = runBlocking {
        answer = emptyList<MuseVmEntry>() to null
        assertNull(sessions().open(scope, allowCache = false))
        assertEquals("Could not fetch Muse VMs (HTTP connection failed)", state.value.errorMessage)
        assertNull(sessions(online = false).open(scope, allowCache = false))
        assertEquals("Wi-Fi is disconnected", state.value.errorMessage)
    }
}
