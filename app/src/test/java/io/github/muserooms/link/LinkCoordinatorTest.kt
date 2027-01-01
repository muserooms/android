package io.github.muserooms.link

import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.service.MuseRoomsRuntime
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The voice link made ahead of a call: whose it is, and when none is made. */
class LinkCoordinatorTest {
    /** Runs what was launched only when told to, so a test can change something in between. */
    private class Steps : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun run() { while (true) (waiting.poll() ?: return).run() }
    }

    private val dir = Files.createTempDirectory("links").toFile()
    private val store = GadgetStateStore(dir)
    private val steps = Steps()
    private val scope = CoroutineScope(SupervisorJob() + steps)
    private var paired = true
    private var inCall = false
    private var online = true
    private var made = 0
    private var connected = true
    private var now = 0L
    private val waited = mutableListOf<Long>()
    private val links = coordinator()
    private fun coordinator(newSession: (() -> LinkSession)? = null): LinkCoordinator {
        val describe = { node: String -> made++; MuseRoomsRuntime.buildDeviceDescription(node) }
        return if (newSession == null) LinkCoordinator(scope, { store.takeIf { paired } }, { connected }, { inCall }, { online }, describe, { now }, { waited += it })
        else LinkCoordinator(scope, { store.takeIf { paired } }, { connected }, { inCall }, { online }, describe, { now }, { waited += it }) { _, _, _ -> newSession() }
    }

    /** Takes connections and says nothing, until the test hangs up on them. */
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val taken = CopyOnWriteArrayList<Socket>()
    private val opened = mutableListOf<OpenSession>()
    /** One whose links open at once. */
    private val ready by lazy {
        thread(isDaemon = true) { runCatching { while (true) taken += server.accept() } }
        coordinator { OpenSession(noiseUrl = "ws://127.0.0.1:${server.localPort}/").also { opened += it }.session }.also { it.cacheVmTarget("owner", "vm", "token", "localhost") }
    }
    private fun until(what: String, so: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000L
        while (true) { steps.run(); if (so()) return; assertTrue(what, System.nanoTime() < end); Thread.sleep(2) }
    }
    /** Makes a link ahead, and has the server hang up on it at [at]. */
    private fun serverHangsUp(at: Long, before: () -> Unit = {}) {
        ready.ensurePrewarmedVoiceLink()
        until("the link is on its way") { taken.size == 1 }
        now = at
        before()
        taken.single().close()
        until("its end is seen") { ready.owner == null || opened.size == 2 }
    }

    init { store.saveNewPairing(pairing("owner")) }

    @After fun close() {
        links.clearPrewarmedVoiceLink(clearVmCache = true)
        ready.clearPrewarmedVoiceLink(clearVmCache = true)
        scope.cancel()
        server.close()
        taken.forEach { it.close() }
        steps.run()
        dir.deleteRecursively()
    }

    private fun pairing(id: String) = SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc", pairingId = id)

    /** The server there never answers, so a link stays on its way; where nobody listens it would be over at once. */
    private fun knowVm(owner: String = "owner") = links.cacheVmTarget(owner, "vm", "token", "127.0.0.1:${server.localPort}")

    @Test fun aLinkIsMadeForTheOwnersMuse() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(1, made)
        assertEquals("owner", links.owner)
        // Still good: no second one beside it.
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(1, made)
    }

    @Test fun noneIsMadeInACallOfflineOrWithoutAMuse() {
        links.ensurePrewarmedVoiceLink()
        knowVm()
        inCall = true
        links.ensurePrewarmedVoiceLink()
        inCall = false; online = false
        links.ensurePrewarmedVoiceLink()
        online = true; paired = false
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(0, made)
    }

    @Test fun aCallThatStartsFirstGetsNoSecondLinkBesideIt() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        inCall = true
        steps.run()
        assertEquals(0, made)
    }

    @Test fun theLastOwnersMuseIsNotCalled() {
        knowVm("last-owner")
        assertNull(links.cachedTarget("owner"))
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(0, made)
    }

    @Test fun aNewPairingWhileItWaitsStopsTheLink() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        store.unpair()
        store.saveNewPairing(pairing("next-owner"))
        steps.run()
        assertEquals(0, made)
    }

    @Test fun aSessionIsNoLongerOwnedAfterANewPairing() {
        val session = links.callSession(knowVm(), "gadget-123abc", store)
        assertTrue(session.isOwned())
        store.unpair()
        assertFalse(session.isOwned())
        store.saveNewPairing(pairing("next-owner"))
        assertFalse(session.isOwned())
    }

    @Test fun aLinkThatNeverOpenedIsNotGivenToACall() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertNull(links.takePrewarmedVoiceLink("owner", "vm"))
        // It is gone, and not offered again.
        assertNull(links.owner)
    }

    @Test fun anOpenLinkIsGivenToOneCallOnly() {
        ready.ensurePrewarmedVoiceLink()
        steps.run()
        assertSame(opened.single().session, ready.takePrewarmedVoiceLink("owner", "vm")?.session)
        assertNull(ready.takePrewarmedVoiceLink("owner", "vm"))
    }

    /** To another VM, of another owner, or too old: the call makes its own, and this one ends. */
    @Test fun aLinkThatDoesNotFitTheCallIsEnded() {
        val wrong = listOf<() -> LinkCoordinator.PrewarmedVoiceLink?>({ ready.takePrewarmedVoiceLink("owner", "another-vm") },
            { ready.takePrewarmedVoiceLink("next-owner", null) }, { now += 24 * 60 * 60_000L; ready.takePrewarmedVoiceLink("owner", "vm") })
        for ((n, take) in wrong.withIndex()) {
            ready.ensurePrewarmedVoiceLink()
            steps.run()
            assertEquals(n + 1, opened.size)
            assertNull(take())
            until("it ends") { !opened[n].session.isReadyAndOpen }
        }
    }

    @Test fun anotherVmTakesThePlaceOfTheLink() {
        ready.ensurePrewarmedVoiceLink()
        steps.run()
        ready.cacheVmTarget("owner", "another-vm", "token", "localhost")
        ready.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(2, opened.size)
        until("the first ends") { !opened[0].session.isReadyAndOpen }
        assertSame(opened[1].session, ready.takePrewarmedVoiceLink("owner", "another-vm")?.session)
    }

    /** The server closes idle links: the next call would otherwise start slowly. */
    @Test fun aLinkTheServerClosesIsMadeAnew() {
        serverHangsUp(at = 15_000L)
        until("a new one") { opened.size == 2 }
        assertEquals("after a short wait", listOf(5_000L), waited)
        assertEquals("owner", ready.owner)
    }

    /** The next one is made after the call, not beside it. */
    @Test fun oneThatACallTookIsNotMadeAnewWhenItCloses() {
        ready.ensurePrewarmedVoiceLink()
        until("the link is on its way") { taken.size == 1 }
        val inUse = ready.takePrewarmedVoiceLink("owner", "vm")!!
        now = 60_000L
        taken.single().close()
        until("its end is seen") { inUse.job.isCompleted }
        steps.run()
        assertEquals(1, opened.size)
        assertEquals(emptyList<Long>(), waited)
    }

    /** Else it would connect again and again to a server that turns it away. */
    @Test fun oneThatClosesSoonOrWhileMuseIsAwayIsNot() {
        serverHangsUp(at = 14_999L)
        assertEquals(1, opened.size)
        taken.clear(); opened.clear()
        serverHangsUp(at = 60_000L) { connected = false }
        assertEquals(1, opened.size)
        assertEquals(emptyList<Long>(), waited)
    }

    @Test fun inAConversationOnlyTheOneForItsNextChatIsMade() {
        inCall = true
        ready.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(0, opened.size)
        ready.ensurePrewarmedVoiceLink(duringCall = true)
        steps.run()
        assertEquals(1, opened.size)
    }

    @Test fun clearingStopsALinkOnItsWayAndKeepsTheAddressUnlessTold() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        links.clearPrewarmedVoiceLink(clearVmCache = false)
        steps.run()
        assertEquals(0, made)
        assertNotNull(links.cachedTarget("owner", "vm"))
        links.clearPrewarmedVoiceLink(clearVmCache = true)
        assertNull(links.cachedTarget("owner", "vm"))
    }
}
