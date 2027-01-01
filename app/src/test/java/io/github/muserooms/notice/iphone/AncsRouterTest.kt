package io.github.muserooms.notice.iphone

import io.github.muserooms.notice.NoticeApp
import io.github.muserooms.phone.calls.PhoneCallList
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AncsRouterTest {
    private val asked = mutableListOf<ByteArray>()
    private val steps = mutableListOf<Pair<Long, () -> Unit>>()
    private val calls = mutableListOf<PhoneCalls>()
    private val news = mutableListOf<PhoneNotice>()
    private val seen = mutableListOf<PhoneNotice>()
    private val gone = mutableListOf<Int>()
    private var wantsNews = true
    private var now = java.time.LocalDateTime.of(2026, 12, 28, 9, 0, 0)

    private val router = AncsRouter(
        ask = { asked += it },
        later = { ms, step -> steps += ms to step },
        calls = PhoneCallList { calls += it },
        onNews = { news += it },
        onGone = { gone += it },
        onCallSeen = { seen += it },
        wantsNews = { wantsNews },
        clock = { now },
    )

    private fun added(uid: Int, category: Int, flags: Int = 0) = router.onEvent(Ancs.Event(Ancs.EVENT_ADDED, flags, category, uid))
    private fun removed(uid: Int) = router.onEvent(Ancs.Event(Ancs.EVENT_REMOVED, 0, 0, uid))
    private fun answer(uid: Int, app: String, title: String, message: String = "", subtitle: String = "") =
        router.onReply(Ancs.Attributes(uid, app, title, message, subtitle, "20261228T090000"))
    private fun runSteps(ms: Long) = steps.filter { it.first == ms }.forEach { it.second() }

    @Test fun aCallRingsUntilThePhoneRemovesIt() {
        added(1, Ancs.CATEGORY_INCOMING_CALL)
        assertEquals(1, asked.size)
        answer(1, NoticeApp.IPHONE_PHONE, "Sato", "Incoming call", "mobile")
        assertEquals(listOf(PhoneCalls(PhoneCaller("Sato", "mobile"))), calls)
        assertEquals("Sato", seen.single().title)
        removed(1)
        assertEquals(PhoneCalls(), calls.last())
    }

    @Test fun anAnsweredCallStopsRingingAndGoesOnUntilThePhoneRemovesIt() {
        added(1, Ancs.CATEGORY_INCOMING_CALL); answer(1, NoticeApp.IPHONE_PHONE, "Sato", "Incoming call")
        removed(1)
        added(2, Ancs.CATEGORY_ACTIVE_CALL); answer(2, NoticeApp.IPHONE_PHONE, "Sato", "Current call")
        assertEquals(PhoneCalls(talking = true), calls.last())
        runSteps(AncsRouter.RING_MAX_MS) // a call may last longer than a ring
        assertEquals(PhoneCalls(talking = true), calls.last())
        removed(2)
        assertEquals(PhoneCalls(), calls.last())
    }

    @Test fun aSecondCallWaitingAndThenGoneShowsTheFirstAgain() {
        added(1, Ancs.CATEGORY_INCOMING_CALL); answer(1, NoticeApp.IPHONE_PHONE, "Sato")
        added(2, Ancs.CATEGORY_INCOMING_CALL); answer(2, NoticeApp.IPHONE_PHONE, "Kato")
        removed(2)
        assertEquals(PhoneCalls(PhoneCaller("Sato")), calls.last())
        removed(1)
        assertEquals(PhoneCalls(), calls.last())
    }

    @Test fun aRingThatIsNeverRemovedStopsOnItsOwn() {
        added(1, Ancs.CATEGORY_INCOMING_CALL); answer(1, NoticeApp.IPHONE_PHONE, "Sato")
        runSteps(AncsRouter.RING_MAX_MS)
        assertEquals(PhoneCalls(), calls.last())
    }

    @Test fun aRemovalBeforeTheAnswerDropsIt() {
        added(1, Ancs.CATEGORY_INCOMING_CALL)
        removed(1)
        answer(1, NoticeApp.IPHONE_PHONE, "Sato")
        assertTrue(calls.isEmpty())
        assertEquals(listOf(1), gone)
    }

    @Test fun category12FromAnotherAppIsNews() {
        added(3, Ancs.CATEGORY_ACTIVE_CALL)
        answer(3, "jp.co.example.news", "Headline", "Body")
        assertTrue(calls.isEmpty())
        router.onReply(Ancs.AppName("jp.co.example.news", "News"))
        assertEquals("News", news.single().appName)
        assertEquals(Ancs.CATEGORY_ACTIVE_CALL, news.single().category)
    }

    @Test fun newsWaitsForItsAppsNameAndShowsWithoutOneInTheEnd() {
        added(4, 4)
        answer(4, "jp.naver.line", "Misaki", "Dinner at 7?\nsee you")
        assertEquals(2, asked.size)
        assertTrue(news.isEmpty())
        runSteps(AncsRouter.NAME_WAIT_MS)
        assertEquals("", news.single().appName)
        assertEquals("Dinner at 7?", news.single().message)
        assertEquals("Dinner at 7?\nsee you", news.single().body)
    }

    @Test fun aKnownAppNameIsUsedAtOnce() {
        added(4, 4); answer(4, "jp.naver.line", "A"); router.onReply(Ancs.AppName("jp.naver.line", "LINE"))
        added(5, 4); answer(5, "jp.naver.line", "B")
        assertEquals(listOf("LINE", "LINE"), news.map { it.appName })
    }

    @Test fun noNewsIsAskedForWhenNotWanted() {
        wantsNews = false
        added(6, 4)
        assertTrue(asked.isEmpty())
    }

    @Test fun silentOrEarlierNotificationsAreNotNews() {
        added(7, 4, Ancs.FLAG_PRE_EXISTING)
        added(8, 4, Ancs.FLAG_SILENT)
        assertTrue(asked.isEmpty())
    }

    @Test fun aResetEndsTheRingAndForgetsWhatWasWaiting() {
        added(1, Ancs.CATEGORY_INCOMING_CALL); answer(1, NoticeApp.IPHONE_PHONE, "Sato")
        added(4, 4); answer(4, "jp.naver.line", "A")
        router.reset()
        assertEquals(PhoneCalls(), calls.last())
        runSteps(AncsRouter.NAME_WAIT_MS)
        assertTrue(news.isEmpty())
    }

    private val before = Ancs.FLAG_PRE_EXISTING
    private fun dated(uid: Int, title: String, date: String) = router.onReply(Ancs.Attributes(uid, "chat", title, "Hi", "", date))
    private fun linkMoves() { router.reset(mayReturn = true); now = now.plusSeconds(3); router.begin() }

    @Test fun aNoticeThatCameWhileTheLinkMovedIsNews() {
        router.onReply(Ancs.AppName("chat", "Chat"))
        added(1, 4); dated(1, "Shown before", "20261228T085958")
        linkMoves()
        // The new link lists all the phone has, with new uids.
        added(11, 4, before); dated(11, "Shown before", "20261228T085958")
        added(12, 4, before); dated(12, "This morning", "20261228T070000")
        added(13, 4, before); dated(13, "Missed", "20261228T090001")
        assertEquals(listOf("Shown before", "Missed"), news.map { it.title })
        runSteps(AncsRouter.CATCH_UP_MS)
        val sofar = asked.size
        added(14, 4, before)
        assertEquals(sofar, asked.size)
    }

    @Test fun whatThePhoneHadAtTheStartOrAfterALongAbsenceIsNotNews() {
        router.begin()
        added(1, 4, before)
        router.reset(mayReturn = true); now = now.plusMinutes(5); router.begin()
        added(2, 4, before)
        router.reset(); now = now.plusSeconds(3); router.begin()
        added(3, 4, before)
        assertTrue(asked.isEmpty())
    }

    @Test fun aRingGoesOnWhileTheLinkMoves() {
        added(1, Ancs.CATEGORY_INCOMING_CALL); answer(1, NoticeApp.IPHONE_PHONE, "Sato")
        linkMoves()
        // The same uid may mean something else on the new link.
        removed(1)
        added(7, Ancs.CATEGORY_INCOMING_CALL, before); answer(7, NoticeApp.IPHONE_PHONE, "Sato")
        runSteps(AncsRouter.HOLD_MS)
        assertEquals(listOf(PhoneCalls(PhoneCaller("Sato"))), calls)
        removed(7)
        assertEquals(PhoneCalls(), calls.last())
    }

    @Test fun aRingThatEndedWhileTheLinkMovedEndsAMomentLater() {
        added(1, Ancs.CATEGORY_INCOMING_CALL); answer(1, NoticeApp.IPHONE_PHONE, "Sato")
        linkMoves()
        assertEquals(1, calls.size)
        runSteps(AncsRouter.HOLD_MS)
        assertEquals(PhoneCalls(), calls.last())
    }
}
