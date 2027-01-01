package io.github.muserooms.notice.scheduled

import io.github.muserooms.FakeContext
import io.github.muserooms.base.RightClock
import io.github.muserooms.link.FakeControlLink
import io.github.muserooms.link.FakeMuse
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
import org.junit.Assert.assertNotEquals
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
    private var installed = 0L
    private val clock = RightClock({ installed })
    private val sender by lazy {
        NoticeSender(CoroutineScope(Dispatchers.Unconfined), state, { store }, link, clock, { now }, { now += it; whileWaiting() })
    }
    private val today = LocalDate.of(2030, 1, 7)
    private val asked = ScheduledNotice("news", LocalTime.of(8, 0), LocalTime.of(9, 0), emptySet(), "left", "small", "The news", null)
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
        val sender = NoticeSender(scope, state, { store }, link, clock, { now }, { now += it })
        repeat(2) { sender.ensureLoop() }
        scope.cancel()
        assertEquals("looked for the link its four minutes, once", 240_000L, now)
    }

    @Test fun withoutAPairingNothingIsDue() {
        state.value = MuseRoomsUiState(isPaired = false)
        dueNow()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        NoticeSender(scope, state, { store }, link, clock, { now }, { now += it }).ensureLoop()
        scope.cancel()
        assertEquals(0, link.asked)
        assertNull("still to come", kept.lastRun)
    }

    /** After a power cut, until the network tells the time. */
    @Test fun whileTheClockIsNotRightNothingIsDue() {
        store.saveNewPairing(testPairing("owner"))
        dueNow()
        installed = System.currentTimeMillis() + 3_600_000L
        val scope = CoroutineScope(Dispatchers.Unconfined)
        NoticeSender(scope, state, { store }, link, clock, { now }, { now += it }).ensureLoop()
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

    /** The service would wait up to a minute between two tries. */
    @Test fun whileTheVmDoesNotAnswerTheLinkIsAskedToTryEveryFifteenSeconds() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        state.value = MuseRoomsUiState(isPaired = true, vmUnreachable = true)
        sender.send(asked)
        assertEquals("at once, and 16 times in four minutes", 17, link.retries)
    }

    @Test fun anOpenLinkIsNotAskedToTryAgain() = runBlocking {
        store.saveNewPairing(testPairing("owner"))
        state.value = MuseRoomsUiState(isPaired = true, vmUnreachable = true)
        link.open = OwnedControlSession("owner", OpenSession().session, 1)
        sender.send(asked.copy(lastRun = today.minusDays(1)))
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

    /** What is left after one showing was sent to a Muse that answers with [status]: its day, the chat it went to, and the chat for the next one. */
    private class Told(val day: LocalDate?, val chat: String, val next: String)
    private fun told(day: Int, status: Int, answer: (String) -> String = { "{}" }): Told {
        store.saveNewPairing(testPairing("owner"))
        keepAsSent()
        return FakeMuse { FakeMuse.Reply(status, answer(JSONObject(it.text).getString("session_id"))) }.use { muse ->
            link.open = OwnedControlSession("owner", muse.session, 1)
            runBlocking { sender.send(asked.copy(lastRun = today.minusDays(day.toLong()))) }
            Told(kept.lastRun, JSONObject(muse.asked.single().text).getString("session_id"), NoticeControls.chat())
        }
    }

    @Test fun oneMuseTookIsNotSentAgainAndTheChatStays() {
        val sent = told(day = 20, status = 200) { """{"session_id":"$it","is_thread":true,"message_id":"m"}""" }
        assertEquals(today, sent.day)
        assertEquals(sent.chat, sent.next)
    }

    /** The app reads this from the SDK's words: they must stay the same. */
    @Test fun oneMuseRefusedIsDueAgainInANewChat() {
        for ((i, status) in listOf(404, 403).withIndex()) told(day = 30 + i, status = status).let {
            assertEquals("$status", today.minusDays(30L + i), it.day)
            assertNotEquals("$status", it.chat, it.next)
        }
    }

    /** Sent twice, the owner would get it twice. */
    @Test fun oneThatMayHaveArrivedIsNotSentAgain() {
        assertEquals(today, told(day = 40, status = 503).day)
        assertEquals("an answer nobody can read", today, told(day = 41, status = 200) { "not JSON" }.day)
    }
}
