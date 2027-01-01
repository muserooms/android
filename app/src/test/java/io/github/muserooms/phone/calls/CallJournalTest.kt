package io.github.muserooms.phone.calls

import io.github.muserooms.notice.NoticeApp
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.phone.calls.CallRecord.Outcome
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallJournalTest {
    private var now = 1_000L
    private val steps = mutableListOf<Pair<Long, () -> Unit>>()
    private val kept = mutableListOf<CallRecord>()
    private val journal = CallJournal({ now }, { ms, step -> steps += now + ms to step }, { kept += it })
    private var noticed = PhoneCalls()
    private var line = HandsFreeState()
    private val hanako = PhoneCaller("Hanako")
    private val number = "03-0000-0000"

    private fun pass(ms: Long) {
        now += ms
        steps.filter { it.first <= now }.also { steps -= it.toSet() }.forEach { it.second() }
    }

    private fun phone(calls: PhoneCalls) { noticed = calls; journal.follow(noticed, line) }
    private fun line(state: HandsFreeState) { line = state; journal.follow(noticed, line) }
    private fun notice(uid: Int, category: Int = 1, app: String = NoticeApp.IPHONE_PHONE) =
        PhoneNotice(uid, app, "", "Hanako", "", category = category)

    private fun ring(uid: Int = 1, app: String = NoticeApp.IPHONE_PHONE) {
        phone(PhoneCalls(hanako))
        journal.seen(notice(uid, app = app))
    }

    @Test
    fun answeredOnTheEchoShow() {
        val idle = HandsFreeState(connected = true)
        line(idle)
        ring()
        line(idle.copy(ringing = true, soundHere = true, number = number))
        pass(5_000)
        line(idle.copy(active = true, soundHere = true, number = number))
        phone(PhoneCalls(talking = true))
        journal.seen(notice(2, category = 12))
        pass(60_000)
        line(idle.copy(active = true, number = number))
        line(idle)
        phone(PhoneCalls())
        assertTrue(kept.isEmpty())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(CallRecord(1_000, notice(1), number, Outcome.ANSWERED, here = true, talkMs = 60_000)), kept)
    }

    @Test
    fun answeredOnThePhoneByNoticesAlone() {
        ring()
        pass(4_000)
        phone(PhoneCalls())  // the ring goes, then the call comes
        pass(500)
        phone(PhoneCalls(talking = true))
        journal.seen(notice(2, category = 12))
        pass(30_000)
        phone(PhoneCalls())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(CallRecord(1_000, notice(1), "", Outcome.ANSWERED, talkMs = 30_000)), kept)
    }

    @Test
    fun soundThatOnlyPassesByIsNotTalkingHere() {
        val idle = HandsFreeState(connected = true)
        line(idle.copy(ringing = true, number = number))
        line(idle.copy(active = true, soundHere = true, number = number))
        pass(500)
        line(idle.copy(active = true, number = number))
        pass(20_000)
        line(idle)
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(Outcome.ANSWERED to false), kept.map { it.outcome to it.here })
    }

    @Test
    fun notAnsweredAndCalledAgainAtOnce() {
        ring(1)
        phone(PhoneCalls())
        pass(1_000)
        ring(2)
        phone(PhoneCalls())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(1 to Outcome.NOT_ANSWERED, 2 to Outcome.NOT_ANSWERED), kept.map { it.notice?.uid to it.outcome })
    }

    @Test
    fun madeByTheOwner() {
        phone(PhoneCalls(talking = true))
        journal.seen(notice(1, category = 12))
        pass(10_000)
        phone(PhoneCalls())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(Outcome.OUTGOING to 10_000L), kept.map { it.outcome to it.talkMs })
    }

    @Test
    fun anotherAppsCallMayHaveBeenAnswered() {
        ring(app = "jp.naver.line")
        phone(PhoneCalls())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(Outcome.UNKNOWN), kept.map { it.outcome })
    }

    @Test
    fun aSecondCallWhileTalkingIsKeptToo() {
        phone(PhoneCalls(talking = true))
        journal.seen(notice(1, category = 12))
        phone(PhoneCalls(PhoneCaller("Taro"), talking = true))
        journal.seen(notice(2).copy(title = "Taro"))
        phone(PhoneCalls())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(2 to Outcome.UNKNOWN, 1 to Outcome.OUTGOING), kept.map { it.notice?.uid to it.outcome })
    }

    /** The notices move to the phone's other link while it rings, and come again with new numbers. */
    @Test
    fun theSameCallWithANewNumberIsKeptOnce() {
        ring(1)
        journal.seen(notice(7))
        phone(PhoneCalls())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(1), kept.map { it.notice?.uid })
    }

    @Test
    fun aCheckOfTheScreenOrTheSoundIsNoCall() {
        phone(PhoneCalls(hanako))
        line(HandsFreeState(active = true, soundHere = true))
        line(HandsFreeState())
        pass(CallJournal.GAP_MS)
        assertTrue(kept.isEmpty())
    }

    @Test
    fun answeredTooSoonToBeSeenRinging() {
        line(HandsFreeState(connected = true, active = true))
        phone(PhoneCalls(talking = true))
        journal.seen(notice(1, category = 12))
        pass(2_000)
        line(HandsFreeState(connected = true))
        phone(PhoneCalls())
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(Outcome.ANSWERED), kept.map { it.outcome })
        line(HandsFreeState(connected = true, active = true, outgoing = true, number = number))
        line(HandsFreeState(connected = true))
        pass(CallJournal.GAP_MS)
        assertEquals(Outcome.OUTGOING, kept.last().outcome)
    }

    @Test
    fun aWithheldCallWithoutANoticeIsKept() {
        line(HandsFreeState(connected = true, ringing = true))
        line(HandsFreeState(connected = true))
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(Outcome.NOT_ANSWERED), kept.map { it.outcome })
    }

    @Test
    fun aCallMadeHereThatNobodyPicksUp() {
        val idle = HandsFreeState(connected = true)
        line(idle)
        line(idle.copy(dialing = true, placedHere = true, soundHere = true, number = number))
        pass(20_000)
        line(idle)
        pass(CallJournal.GAP_MS)
        assertEquals(listOf(CallRecord(1_000, null, number, Outcome.OUTGOING)), kept)
    }
}
