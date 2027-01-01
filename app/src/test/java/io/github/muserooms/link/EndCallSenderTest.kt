package io.github.muserooms.link

import io.github.muserooms.base.AppTexts
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.state.Problem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The end of a conversation Muse did not confirm: the wake word waits for it, says why, and is not paused for ever. */
class EndCallSenderTest {
    @get:Rule val temp = TemporaryFolder()
    private val store by lazy { GadgetStateStore(temp.root) }
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, pairedOwnerKey = "owner", wakeListeningActive = true))
    private val wakeCalls = WakeCallGuard()
    private var reconnects = 0
    private val waits = mutableListOf<Long>()
    private var whileWaiting: suspend () -> Unit = {}
    private var link: OwnedControlSession? = null
    private val ends = EndCallSender(CoroutineScope(Dispatchers.Unconfined), state, { store }, { link }, wakeCalls, AppTexts { null },
        reconnect = { reconnects++ }, pause = { waits += it; whileWaiting() })

    @Before fun paired() { store.saveNewPairing(testPairing("owner")) }

    private fun unconfirmed(vm: String = "vm") = ends.enqueue("owner", vm, "call", ByteArray(0), autoFlush = false)

    @Test fun theWarningStaysForAsLongAsTheWakeWordIsPaused() {
        unconfirmed()
        assertTrue(ends.paused)
        assertFalse(state.value.wakeListeningActive)
        assertTrue(ends.showsWarning(state.value))
        // Another error took its place: once that is over, this one is back.
        val other = state.value.copy(problem = Problem(Problem.Kind.NO_WIFI, "Wi-Fi is disconnected"))
        assertFalse(ends.showsWarning(other))
        assertTrue(ends.showsWarning(ends.withoutError(other)))
        ends.clear()
        assertEquals("", ends.withoutError(other).errorMessage)
    }

    @Test fun afterThreeTriesWithoutAnAnswerTheWakeWordIsHeardAgain() = runBlocking {
        unconfirmed()
        link = OwnedControlSession("owner", OpenSession().session, 1)
        val heardBefore = wakeCalls.generation
        repeat(2) { ends.flush("owner"); assertTrue(ends.paused) }
        assertTrue(ends.showsWarning(state.value))
        ends.flush("owner")
        assertFalse(ends.paused)
        assertEquals("", state.value.errorMessage)
        assertEquals(ErrorSeverity.NONE, state.value.errorSeverity)
        // What the detector heard while it was paused starts nothing.
        assertFalse(wakeCalls.accepts(heardBefore))
    }

    /** The call that failed often took the link down with it. */
    @Test fun itGoesOnTryingByItselfAndOpensTheLinkAnewOnce() {
        whileWaiting = { if (waits.size == 5) link = OwnedControlSession("owner", OpenSession().session, 1) }
        ends.enqueue("owner", "vm", "call", ByteArray(0))
        assertEquals("three tries once the link is there", listOf(4_000L, 8_000L, 16_000L, 30_000L, 30_000L, 30_000L, 30_000L), waits)
        assertEquals(1, reconnects)
        assertFalse(ends.paused)
        assertEquals("", state.value.errorMessage)
    }

    @Test fun overALinkThatIsOpenNothingIsOpenedAnew() {
        link = OwnedControlSession("owner", OpenSession().session, 1)
        ends.enqueue("owner", "vm", "call", ByteArray(0))
        assertEquals("the first try came at once", 2, waits.size)
        assertEquals(0, reconnects)
        assertFalse(ends.paused)
    }

    @Test fun itStopsOnceNothingIsLeftToSend() {
        whileWaiting = { ends.clear() }
        ends.enqueue("owner", "vm", "call", ByteArray(0))
        assertEquals(1, waits.size)
        assertEquals("", state.value.errorMessage)
    }

    @Test fun itIsSentOnlyToTheMuseOfThatCall() = runBlocking {
        unconfirmed()
        val opened = OpenSession()
        val others = listOf(null, OwnedControlSession("last-owner", opened.session, 1), OwnedControlSession("owner", OpenSession("another-vm").session, 1))
        // No try is counted for these: more than three would give it up.
        for (other in others) { link = other; repeat(4) { ends.flush("owner") } }
        opened.open = false
        link = OwnedControlSession("owner", opened.session, 1)
        repeat(4) { ends.flush("owner") }
        assertTrue(ends.paused)
        assertTrue(ends.hasPending("owner"))
    }

    /** What was said belongs to the last owner: its end is not sent with the next one's pairing. */
    @Test fun afterANewPairingNothingIsSentForTheLastOwner() = runBlocking {
        unconfirmed()
        link = OwnedControlSession("owner", OpenSession().session, 1)
        store.unpair()
        store.saveNewPairing(testPairing("next-owner"))
        val heardBefore = wakeCalls.generation
        repeat(4) { ends.flush("owner") }
        assertFalse(ends.hasPending("owner"))
        assertFalse("the wake word is the next owner's now", ends.paused)
        // It was dropped, not tried: three tries would have started the detector anew.
        assertTrue(wakeCalls.accepts(heardBefore))
    }

    @Test fun theNextOwnerSeesNoWarningOfTheLastOnes() {
        state.value = state.value.copy(pairedOwnerKey = "next-owner")
        unconfirmed()
        assertEquals("", state.value.errorMessage)
        store.unpair()
        store.saveNewPairing(testPairing("next-owner"))
        ends.retainOwner("next-owner")
        assertFalse(ends.paused)
        assertFalse(ends.hasPending("owner"))
    }

    /** What Muse answers to the end of a call. */
    private fun withMuse(status: Int, answer: String, test: suspend (FakeMuse) -> Unit) =
        FakeMuse { FakeMuse.Reply(status, answer) }.use { muse -> link = OwnedControlSession("owner", muse.session, 1); runBlocking { test(muse) } }

    @Test fun onceMuseConfirmsItTheWakeWordIsHeardAgainAtOnce() = withMuse(200, """{"ok":true,"result":{"ok":true}}""") { muse ->
        ends.enqueue("owner", "vm", "call", """{"call_id":"call"}""".toByteArray(), autoFlush = false)
        val heardBefore = wakeCalls.generation
        ends.flush("owner")
        assertEquals(listOf("POST" to "/voice/end-call"), muse.asked.map { it.method to it.path })
        assertEquals("""{"call_id":"call"}""", muse.asked.single().text)
        assertFalse(ends.paused)
        assertFalse(ends.hasPending("owner"))
        assertEquals("", state.value.errorMessage)
        assertFalse("what was heard meanwhile starts nothing", wakeCalls.accepts(heardBefore))
    }

    @Test fun anEndMuseRefusesIsNotSentAgain() = withMuse(404, "{}") { muse ->
        unconfirmed()
        repeat(3) { ends.flush("owner") }
        assertEquals(1, muse.asked.size)
        assertFalse(ends.paused)
    }

    @Test fun anAnswerThatSaysNothingIsAskedForAgain() = withMuse(500, "") { muse ->
        unconfirmed()
        repeat(2) { ends.flush("owner") }
        assertTrue(ends.paused)
        assertEquals(2, muse.asked.size)
    }

    /** Two ends wait, and the owner pairs anew between them: the second is not the next owner's. */
    @Test fun aNewPairingWhileOneIsSentKeepsTheOthersBack() {
        for (call in listOf("one", "two")) ends.enqueue("owner", "vm", call, call.toByteArray(), autoFlush = false)
        FakeMuse {
            store.unpair(); store.saveNewPairing(testPairing("next-owner"))
            FakeMuse.Reply(200, """{"ok":true,"result":{"ok":true}}""")
        }.use { muse ->
            link = OwnedControlSession("owner", muse.session, 1)
            runBlocking { ends.flush("owner") }
            assertEquals(listOf("one"), muse.asked.map { it.text })
        }
    }

    @Test fun anotherErrorOnTheScreenStaysWhenTheEndIsConfirmed() = withMuse(200, """{"ok":true,"result":{"ok":true}}""") {
        unconfirmed()
        state.value = state.value.copy(problem = Problem(Problem.Kind.NO_WIFI, "Wi-Fi is disconnected"))
        ends.flush("owner")
        assertFalse(ends.paused)
        assertEquals("Wi-Fi is disconnected", state.value.errorMessage)
    }
}
