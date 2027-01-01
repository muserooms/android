package io.github.muserooms.link

import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.EndReason
import io.github.muserooms.muse.protocol.GadgetService
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkOutcome
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.MuseVmEntry
import io.github.muserooms.muse.protocol.ServiceConnection
import io.github.muserooms.muse.protocol.ServiceEvent
import io.github.muserooms.muse.protocol.ServicePolicy
import io.github.muserooms.muse.protocol.WaitReason
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.service.ServiceEventsTest
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What the link does with the service's events, and what it asks of the rest of the app. How they show is in [ServiceEventsTest]. */
class MuseLinkTest {
    private class Room : MuseLink.Room {
        val calls = mutableListOf<String>()
        override val inCall = false
        override var started = false
        val services = mutableListOf<GadgetService>()
        override fun newService(store: GadgetStateStore, onEvent: (ServiceEvent) -> Unit): GadgetService {
            check(started)
            // Offline it asks nothing of the network and only waits.
            return GadgetService(store, MuseRoomsRuntime.buildDeviceDescription("test"), onEvent = onEvent, policy = ServicePolicy(isNetworkAvailable = { false })).also { services += it }
        }
        override fun closeSoundPlayer() { calls += "sound" }
        override fun clearWifiWarning() { calls += "wifi" }
        override fun serviceWaits(reason: WaitReason) { calls += "waits $reason" }
        /** What happens while the chats of the new connection are read. */
        var whileReadingChats = {}
        override fun mainChatNames(): Set<String> { whileReadingChats(); return emptySet() }
        override fun savedPinned(ownerKey: String) = "Note of $ownerKey"
        override fun connected(session: LinkSession, ownerKey: String) { calls += "connected" }
        override fun unpaired(hangupReason: EndReason, message: String) { calls += "unpaired ${hangupReason.code}" }
    }

    @get:Rule val temp = TemporaryFolder()
    private val store by lazy { GadgetStateStore(temp.root) }
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, pairedOwnerKey = "owner", linkConnected = true))
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val texts = AppTexts { null }
    private val room = Room()
    private val links = LinkCoordinator(scope, { store }, { true }, { false }, { false }, MuseRoomsRuntime::buildDeviceDescription)
    private val endCalls = EndCallSender(scope, state, { store }, { null }, WakeCallGuard(), texts, {})
    /** What happens while the files of the owner are looked for. */
    private var whileLookingForFiles = {}
    private val link = MuseLink(scope, state, Any(), { store }, { whileLookingForFiles(); temp.root }, links, endCalls, texts, room)

    @Before fun paired() { store.saveNewPairing(testPairing("owner")) }

    /** As the official clients: what the list says of the VM's state changes nothing. */
    @Test fun aChosenVmOnlyClearsTheWifiWarning() {
        val before = state.value
        for (suspended in listOf(false, true)) link.onServiceEvent(ServiceEvent.VmChosen("vm", suspended))
        assertEquals(listOf("wifi", "wifi"), room.calls)
        assertEquals(before, state.value)
    }

    @Test fun onlyAVmThatDoesNotAnswerCountsAsUnreachable() {
        for (outcome in listOf(LinkOutcome.CLOSED, LinkOutcome.AUTH_REJECTED, LinkOutcome.FORBIDDEN)) {
            link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.UNREACHABLE))
            assertTrue(state.value.vmUnreachable)
            link.onServiceEvent(ServiceEvent.Waiting(2_000, WaitReason.RETRY))
            assertTrue("through the wait that follows", state.value.vmUnreachable)
            link.onServiceEvent(ServiceEvent.Disconnected("vm", outcome))
            assertFalse("$outcome", state.value.vmUnreachable)
        }
        for (reason in listOf(WaitReason.OFFLINE, WaitReason.TOKEN, WaitReason.NO_VM)) {
            link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.UNREACHABLE))
            link.onServiceEvent(ServiceEvent.Waiting(2_000, reason))
            assertFalse("$reason", state.value.vmUnreachable)
        }
    }

    @Test fun aWaitIsPassedOn() {
        link.onServiceEvent(ServiceEvent.Waiting(2_000, WaitReason.RETRY))
        assertEquals(listOf("waits RETRY"), room.calls)
    }

    @Test fun aClosedLinkStopsItsSoundAndSaysReconnecting() {
        link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.CLOSED))
        assertEquals(listOf("sound"), room.calls)
        assertFalse(state.value.linkConnected)
        assertTrue(state.value.linkStatusText.contains("reconnecting"))
    }

    @Test fun aLinkTheAppStoppedLeavesTheScreenAlone() {
        val before = state.value
        link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.STOPPED))
        assertEquals(before, state.value)
    }

    @Test fun theEndOfThePairingSaysWhy() {
        link.onServiceEvent(ServiceEvent.TokenRefused(interruptedRotation = false))
        link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.UNPAIRED))
        // Still paired on this device: nothing to do.
        link.onServiceEvent(ServiceEvent.Unpaired)
        store.unpair()
        link.onServiceEvent(ServiceEvent.Unpaired)
        assertEquals(listOf("unpaired refresh_rejected", "sound", "unpaired remote_unpair", "unpaired remote_unpair"), room.calls)
    }

    @Test fun aSessionThatClosedBeforeItRegisteredIsNotKept() {
        link.onRegistered("owner", "user", "vm", "token", "localhost", closedSession(), "Muse")
        assertNull(link.control)
        assertFalse(link.isLive())
        assertEquals(emptyList<String>(), room.calls)
    }

    @Test fun reconnectingClearsTheErrorAndSaysSo() {
        state.value = state.value.copy(problem = Problem(Problem.Kind.NO_WIFI, "Wi-Fi is disconnected"))
        link.reconnectNow()
        assertEquals("", state.value.errorMessage)
        assertFalse(state.value.linkConnected)
        assertTrue(state.value.linkStatusText.contains("reconnecting"))
    }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!done()) { check(System.nanoTime() < end) { what }; Thread.sleep(5) }
    }

    @Test fun oneServiceRunsUntilItIsStopped() {
        room.started = true
        link.ensureService()
        until("it waits for the network") { link.waiting }
        link.ensureService()
        link.connectNewOwner("owner")
        link.reconnect()
        assertEquals("the same one goes on", 1, room.services.size)
        link.stopService()
        assertFalse(link.waiting)
        assertFalse(room.services.single().isRunning)
        link.ensureService()
        assertEquals(2, room.services.size)
        link.stopService()
    }

    @Test fun aRegisteredConnectionIsTheLinkAndItsOwnersName() {
        state.value = state.value.copy(linkConnected = false, vmUnreachable = true)
        val opened = OpenSession("vm-2")
        val pairing = store.loadPairing()!!
        val vm = MuseVmEntry("", "token", "", "vm-2", isDefault = true)
        // Only the SDK makes one.
        val connection = ServiceConnection::class.java.declaredConstructors.first { it.parameterCount == 5 }
            .newInstance(pairing, vm, "vm-2", "localhost", opened.session) as ServiceConnection
        link.onServiceEvent(ServiceEvent.Registered("vm-2", "Sample", connection))
        assertSame(opened.session, link.control?.session)
        assertEquals("Sample connected", state.value.linkStatusText)
        assertEquals("user", state.value.pairedUsername)
        assertFalse(state.value.vmUnreachable)
        assertEquals("vm-2", links.cachedVmTarget?.vmId)
    }

    /** The service refreshed it meanwhile: nothing is sent, and the next call looks its VM up with the new token. */
    @Test fun aTokenRefreshedMeanwhileDropsTheVmKeptWithTheOldOne() {
        val old = store.loadPairing()!!
        store.unpair()
        store.saveNewPairing(old.copy(refreshToken = "newer"))
        links.cacheVmTarget("owner", "vm", "token", "localhost")
        assertEquals(true to 200, runBlocking { link.rotateToken(old) })
        assertNull(links.cachedVmTarget)
        assertEquals("still paired", emptyList<String>(), room.calls)
    }

    @Test fun theTokenOfTheLastOwnerIsNotRefreshed() {
        val last = store.loadPairing()!!
        store.unpair()
        store.saveNewPairing(testPairing("next-owner"))
        links.cacheVmTarget("next-owner", "vm", "token", "localhost")
        assertEquals(false to null, runBlocking { link.rotateToken(last) })
        assertEquals("vm", links.cachedVmTarget?.vmId)
        assertEquals(emptyList<String>(), room.calls)
    }

    @Test fun whyItWaitsIsSaidToWhomItConcerns() {
        link.onServiceEvent(ServiceEvent.Waiting(2_000, WaitReason.NO_VM))
        assertFalse(state.value.linkConnected)
        assertEquals("Waiting for VM", state.value.linkStatusText)
        // Paired: that the service waits for a pairing is only a moment's.
        link.onServiceEvent(ServiceEvent.Waiting(2_000, WaitReason.UNPAIRED))
        assertEquals("Waiting for VM", state.value.linkStatusText)

        state.value = MuseRoomsUiState(isPaired = false)
        for (reason in listOf(WaitReason.OFFLINE, WaitReason.TOKEN, WaitReason.NO_VM)) link.onServiceEvent(ServiceEvent.Waiting(2_000, reason))
        assertEquals("setting up, none of them shows", MuseRoomsUiState(isPaired = false), state.value)
        link.onServiceEvent(ServiceEvent.Waiting(2_000, WaitReason.UNPAIRED))
        assertEquals("Unpaired", state.value.linkStatusText)
    }

    @Test fun whatOnlyTheLogIsToldLeavesTheScreenAlone() {
        val before = state.value
        for (event in listOf(ServiceEvent.Connecting("vm"), ServiceEvent.SdkTokenChanged, ServiceEvent.CommandsOmitted(setOf("a")), ServiceEvent.Registered("vm", "Muse"))) {
            link.onServiceEvent(event)
        }
        assertEquals(before, state.value)
        assertNull(link.control)
    }

    /** [Room.newService] fails the test if it is asked. */
    @Test fun beforeTheAppStartedThereIsNoService() {
        link.ensureService()
        link.connectNewOwner("owner")
        assertFalse(link.waiting)
        link.stopService()
    }

    private fun register(link: MuseLink, session: OpenSession, owner: String = "owner", name: String? = "Muse", seq: Long = 1) =
        link.onRegistered(owner, "user", "vm", "token", "localhost", session.session, name, seq)

    @Test fun anOpenLinkShowsAsConnectedAndLeadsToItsVm() {
        state.value = state.value.copy(linkConnected = false, vmUnreachable = true)
        val opened = OpenSession()
        register(link, opened, name = " ")
        assertTrue(state.value.linkConnected)
        assertFalse(state.value.vmUnreachable)
        // Without a name of her own she is Muse.
        assertEquals("Muse connected", state.value.linkStatusText)
        assertTrue(link.isLive("owner"))
        assertFalse(link.isLive("last-owner"))
        assertEquals("vm", links.cachedVmTarget?.vmId)
        assertEquals(listOf("connected"), room.calls)
        // Closed since: it is not kept.
        opened.open = false
        assertFalse(link.isLive())
        assertNull(link.control)
    }

    @Test fun aLinkOfTheLastOwnerIsNotTaken() {
        store.unpair()
        store.saveNewPairing(testPairing("next-owner"))
        val before = state.value
        register(link, OpenSession())
        assertNull(link.control)
        assertNull(links.cachedVmTarget)
        assertEquals(before, state.value)
        assertEquals(emptyList<String>(), room.calls)
    }

    @Test fun anOlderLinkThatRegistersLateReplacesOnlyAClosedOne() {
        val newer = OpenSession()
        val older = OpenSession()
        register(link, newer, seq = 2)
        register(link, older, name = "Late", seq = 1)
        assertSame(newer.session, link.control?.session)
        assertEquals("Muse", state.value.museName)
        newer.open = false
        register(link, older, name = "Late", seq = 1)
        assertSame(older.session, link.control?.session)
        assertEquals("Late", state.value.museName)
    }

    /** One that is good is not lost to one that closed already, or that another owner opened. */
    @Test fun aLinkThatIsNoGoodLeavesTheOpenOneAlone() {
        val good = OpenSession()
        register(link, good)
        register(link, OpenSession().also { it.open = false }, seq = 2)
        assertSame(good.session, link.control?.session)
        register(link, OpenSession(), owner = "last-owner", seq = 3)
        assertSame(good.session, link.control?.session)
        assertTrue(state.value.linkConnected)
    }

    @Test fun aLinkThatClosesWhileItRegistersIsNotShownAsConnected() {
        state.value = state.value.copy(linkConnected = false)
        val opened = OpenSession()
        room.whileReadingChats = { opened.open = false }
        val before = state.value
        register(link, opened)
        assertEquals(before, state.value)
    }

    @Test fun anotherOwnerWhoPairsWhileItRegistersGetsNothingOfIt() {
        whileLookingForFiles = {
            whileLookingForFiles = {}
            store.unpair()
            store.saveNewPairing(testPairing("next-owner"))
        }
        val before = state.value
        register(link, OpenSession())
        assertEquals(before, state.value)
        assertEquals(emptyList<String>(), room.calls)
    }

    @Test fun reconnectingKeepsWhatTheOwnerSeesAndAnotherOwnerSeesTheirOwn() {
        state.value = state.value.copy(transcriptText = "Hello", pinnedNotice = "Milk")
        register(link, OpenSession())
        assertEquals("Hello", state.value.transcriptText)
        assertEquals("Milk", state.value.pinnedNotice)
        state.value = state.value.copy(pairedOwnerKey = "last-owner")
        register(link, OpenSession(), seq = 2)
        assertEquals("", state.value.transcriptText)
        assertEquals("Note of owner", state.value.pinnedNotice)
        assertEquals("owner", state.value.pairedOwnerKey)
    }

    /** Pairing again gives a new key for the same owner and Muse: the chats made here are still theirs. */
    @Test fun theChatsOfTheLastPairingWithThisMuseAreThereAgain() {
        val chats = runBlocking { ChatTargets().create("Cooking", true, "vm") { _, _ -> } }
        chats.save(temp.root, "last-pairing")
        state.value = state.value.copy(pairedOwnerKey = "last-pairing", chats = ChatTargets())
        register(link, OpenSession())
        assertEquals(chats, state.value.chats)
        // And stay when it only connects again.
        register(link, OpenSession(), seq = 2)
        assertEquals(chats, state.value.chats)
    }

    @Test fun aConnectionThatDoesNotTellTheNameKeepsTheOneKnown() {
        register(link, OpenSession(), name = "Jolly")
        register(link, OpenSession(), name = null, seq = 2)
        assertEquals("Jolly", state.value.museName)
        register(link, OpenSession(), name = " ", seq = 3)
        assertEquals("Jolly", state.value.museName)
        state.value = state.value.copy(pairedOwnerKey = "last-owner")
        register(link, OpenSession(), name = null, seq = 4)
        assertEquals("not another owner's", "Muse", state.value.museName)
    }

    @Test fun theEndOfAnOldLinkDoesNotTakeTheNewOneOffTheScreen() {
        register(link, OpenSession())
        link.onServiceEvent(ServiceEvent.Disconnected("vm", LinkOutcome.CLOSED))
        assertTrue(state.value.linkConnected)
        assertTrue(link.isLive("owner"))
    }

    @Test fun aNewPairingDropsTheLinkOfTheLastOne() {
        register(link, OpenSession())
        link.dropStale()
        assertTrue(link.isLive("owner"))
        store.unpair()
        store.saveNewPairing(testPairing("next-owner"))
        link.dropStale()
        assertNull(link.control)
    }

    /** It says why the wake word is not heard, which a new connection does not settle. */
    @Test fun theWarningOfAnUnconfirmedEndOutlivesANewConnection() {
        endCalls.enqueue("owner", "vm", "call", ByteArray(0), autoFlush = false)
        val warning = state.value.errorMessage
        assertTrue(warning, "wake-word listening is paused" in warning)
        link.reconnectNow()
        assertEquals(warning, state.value.errorMessage)
        register(link, OpenSession())
        assertEquals(warning, state.value.errorMessage)
        assertTrue(state.value.linkConnected)
    }
}
