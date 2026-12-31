package io.github.muserooms.link

import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Which avatar fetches start, and which stop with their owner. */
class AvatarRoundsTest {
    /** Runs what was launched only when told to, so a test can change something in between. */
    private class Steps : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun run() { while (true) (waiting.poll() ?: return).run() }
    }

    @get:Rule val temp = TemporaryFolder()
    private val store by lazy { GadgetStateStore(temp.root) }
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true))
    private val steps = Steps()
    private val link = FakeControlLink()
    private var started = true
    private val avatars = AvatarRounds(CoroutineScope(SupervisorJob() + steps), state, Any(), { store }, { temp.root }, { started }, link)

    @Before fun paired() = store.saveNewPairing(testPairing("owner")).let { }

    @Test fun oneFetchAtATime() {
        avatars.fetch()
        avatars.fetch()
        steps.run()
        assertEquals(1, link.asked)
        avatars.fetch()
        steps.run()
        assertEquals(2, link.asked)
    }

    @Test fun noneBeforeTheAppStarted() {
        started = false
        avatars.fetch()
        steps.run()
        assertEquals(0, link.asked)
    }

    @Test fun unpairingStopsAFetch() {
        avatars.fetch()
        avatars.keepOnly("")
        steps.run()
        assertEquals(0, link.asked)
        // The next one can start.
        avatars.fetch()
        steps.run()
        assertEquals(1, link.asked)
    }

    @Test fun aFetchThatHasNoOwnerYetGoesOnForTheNewOne() {
        avatars.fetch()
        avatars.keepOnly("owner")
        steps.run()
        assertEquals(1, link.asked)
    }

    @Test fun aClosedLinkOrAnotherOwnersShowsNoLoading() {
        for (owner in listOf("owner", "last-owner")) {
            link.open = OwnedControlSession(owner, closedSession(), 1)
            avatars.fetch()
            steps.run()
            assertFalse(state.value.avatarLoading)
        }
    }

    /** Each look is a request to Muse's VM: often only while the owner sees her. */
    @Test fun itLooksEveryFiveMinutesAndMoreOftenInAConversation() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val waits = mutableListOf<Long>()
        val over = Channel<Unit>()
        val avatars = AvatarRounds(scope, state, Any(), { store }, { temp.root }, { true }, link) { waits += it; over.receive() }
        repeat(2) { avatars.ensureLoop() }
        assertEquals("one loop", listOf(300_000L), waits)
        over.trySend(Unit)
        assertEquals("not without a link", 0, link.asked)
        state.value = state.value.copy(linkConnected = true)
        over.trySend(Unit)
        assertEquals(1, link.asked)
        waits.clear()
        state.value = state.value.copy(callPhase = CallPhase.CONNECTING)
        state.value = state.value.copy(callPhase = CallPhase.LISTENING)
        assertEquals("from the start of the conversation, once", listOf(30_000L), waits)
        over.trySend(Unit)
        assertEquals(2, link.asked)
        scope.cancel()
    }

    @Test fun aFetchThatFailsStopsLoadingAndLetsTheNextOneTry() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val avatars = AvatarRounds(scope, state, Any(), { store }, { temp.root }, { true }, link)
        link.open = OwnedControlSession("owner", OpenSession().session, 1)
        repeat(2) { i ->
            avatars.fetch()
            scope.coroutineContext.job.children.toList().joinAll()
            assertFalse(state.value.avatarLoading)
            assertFalse(state.value.avatarAssets.hasAnyMedia)
            assertEquals(i + 1, link.asked)
        }
    }
}
