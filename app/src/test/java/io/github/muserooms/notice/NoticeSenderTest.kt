package io.github.muserooms.notice

import io.github.muserooms.FakeContext
import io.github.muserooms.link.FakeControlLink
import io.github.muserooms.link.OpenSession
import io.github.muserooms.link.OwnedControlSession
import io.github.muserooms.link.closedSession
import io.github.muserooms.link.testPairing
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.state.MuseRoomsUiState
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** How long a due notice waits for the link, and what becomes of it without one. */
class NoticeSenderTest {
    @get:Rule val temp = TemporaryFolder()
    private val app by lazy { FakeContext(temp.root) }
    private val store by lazy { GadgetStateStore(temp.newFolder("store")) }
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true))
    private val link = FakeControlLink()
    private var now = 0L
    private var whileWaiting = {}
    private val woken = mutableListOf<String>()
    private var wakeFails: Exception? = null
    private val sender by lazy {
        NoticeSender(CoroutineScope(Dispatchers.Unconfined), state, { store }, link, { now }, { now += it; whileWaiting() }) { _, _, vm ->
            woken += vm
            wakeFails?.let { throw it }
        }
    }
    private val today = LocalDate.of(2030, 1, 7)
    private val asked = NoticeControls.Notice("news", LocalTime.of(8, 0), LocalTime.of(9, 0), emptySet(), "left", "small", "The news", null)
    /** As takeDue gives it: not marked, while the kept one is marked as sent. */
    private val kept get() = NoticeControls.all().single()

    @Before fun start() = keepAsSent()

    private fun keepAsSent() {
        val notice = JSONObject().put("name", "news").put("time", "08:00").put("until", "09:00").put("days", "")
            .put("side", "left").put("size", "small").put("request", "The news").put("last_run", today.toString())
        temp.root.resolve("notices.json").writeText(JSONObject().put("notices", JSONArray().put(notice)).toString())
        NoticeControls.load(app)
        assertEquals(today, kept.lastRun)
    }

    @After fun forget() {
        temp.root.resolve("notices.json").delete()
        NoticeControls.load(app)
    }

    @Test fun withoutAPairingNothingIsTried() = runBlocking {
        sender.send(asked)
        assertEquals(0, link.asked)
        assertEquals(0L, now)
    }

    /** Writes the notice down anew, for this very minute and not sent yet. */
    private fun dueNow() {
        val clock = java.time.LocalDateTime.now()
        fun at(t: java.time.LocalDateTime) = "%02d:%02d".format(t.hour, t.minute)
        val notice = JSONObject().put("name", "news").put("time", at(clock)).put("until", at(clock.plusHours(1))).put("days", "")
            .put("side", "left").put("size", "small").put("request", "The news")
        temp.root.resolve("notices.json").writeText(JSONObject().put("notices", JSONArray().put(notice)).toString())
        NoticeControls.load(app)
    }

    @Test fun whatIsDueIsSentByItself() {
        store.saveNewPairing(testPairing("owner"))
        dueNow()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val sender = NoticeSender(scope, state, { store }, link, { now }, { now += it }) { _, _, _ -> }
        repeat(2) { sender.ensureLoop() }
        scope.cancel()
        assertEquals("looked for the link its four minutes, once", 240_000L, now)
    }

    @Test fun withoutAPairingNothingIsDue() {
        state.value = MuseRoomsUiState(isPaired = false)
        dueNow()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        NoticeSender(scope, state, { store }, link, { now }, { now += it }) { _, _, _ -> }.ensureLoop()
        scope.cancel()
        assertEquals(0, link.asked)
        assertNull("still to come", kept.lastRun)
    }

    @Test fun oneAskedForNowIsSentWhetherItIsDueOrNot() {
        store.saveNewPairing(testPairing("owner"))
        sender.sendNow(asked)
        assertEquals(240_000L, now)
    }

    @Test fun withoutALinkItIsDueAgainAfterFourMinutes() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        sender.send(asked)
        assertEquals(240_000L, now)
        assertEquals(0, link.retries)
        assertNull(kept.lastRun)
    }

    /** A link that found Muse asleep would wait minutes before it looks again. */
    @Test fun whileMuseRestsTheLinkIsAskedToLookEveryFifteenSeconds() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        state.value = MuseRoomsUiState(isPaired = true, linkResting = true)
        sender.send(asked)
        assertEquals(16, link.retries)
    }

    @Test fun aWakeThatFailsStillLeavesTheLinkItsFourMinutes() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        state.value = MuseRoomsUiState(isPaired = true, suspendedVmId = "vm")
        wakeFails = java.io.IOException("no answer")
        sender.send(asked)
        assertEquals(listOf("vm"), woken)
        assertEquals(1, link.retries)
        assertEquals(240_000L, now)
    }

    @Test fun beingStoppedWhileWakingSendsNothingMore() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        state.value = MuseRoomsUiState(isPaired = true, suspendedVmId = "vm")
        wakeFails = CancellationException("stopped")
        try {
            sender.send(asked)
            fail("went on")
        } catch (_: CancellationException) {
        }
        assertEquals(0, link.retries)
        assertEquals(0L, now)
    }

    @Test fun aLinkOfAnotherOwnerOrAClosedOneIsNotUsed() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        for (owner in listOf("last-owner", "owner")) {
            now = 0
            link.open = OwnedControlSession(owner, closedSession(), 1)
            sender.send(asked)
            assertEquals(240_000L, now)
        }
    }

    @Test fun oneThatNeverLeftIsSentThreeTimesAtMost() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        link.open = OwnedControlSession("owner", OpenSession().session, 1)
        repeat(2) {
            keepAsSent()
            sender.send(asked)
            assertNull("due again", kept.lastRun)
        }
        keepAsSent()
        sender.send(asked)
        assertEquals("given up for today", today, kept.lastRun)
        assertEquals("an open link is not waited for", 0L, now)
    }

    @Test fun aLinkThatComesUpMeanwhileIsUsedAtOnce() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        whileWaiting = { if (now == 6_000L) link.open = OwnedControlSession("owner", OpenSession().session, 1) }
        sender.send(asked.copy(lastRun = today.minusDays(1)))
        assertEquals(6_000L, now)
    }
}
