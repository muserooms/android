package io.github.muserooms.phone

import io.github.muserooms.notice.NoticeApp
import io.github.muserooms.notice.iphone.Ancs
import io.github.muserooms.notice.iphone.AncsRouter
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.phone.calls.AnsweredRing
import io.github.muserooms.phone.calls.CallFaces
import io.github.muserooms.phone.calls.HandsFreeState
import io.github.muserooms.phone.calls.PhoneCallList
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import io.github.muserooms.ui.call.CallArrival
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A call all the way: from the bytes the iPhone sends over Bluetooth to the card, with the real parts in between. */
class IncomingCallPathTest {
    private var now = 0L
    private val steps = mutableListOf<Pair<Long, () -> Unit>>()
    private val asked = mutableListOf<ByteArray>()
    private val news = mutableListOf<PhoneNotice>()
    private val faces = mutableListOf<CallFace?>()
    private val arrivals = mutableListOf<CallArrival.Step>()

    private val arrival = CallArrival()
    private fun later(ms: Long, step: () -> Unit) { steps += now + ms to step }
    private val card = CallFaces({ now }, ::later) { faces += it; arrivals += arrival.follow(it) }
    private val answered = AnsweredRing()
    private var noticed = PhoneCalls()
    private var atLine = HandsFreeState()
    private fun both() = card.follow(answered.without(noticed, atLine), atLine, muted = false)
    private val router = AncsRouter({ asked += it }, ::later, calls = PhoneCallList { noticed = it; both() }, onNews = { news += it }, wantsNews = { true })
    private val reply = Ancs.Answer()

    private fun pass(ms: Long) {
        val end = now + ms
        while (true) {
            val next = steps.filter { it.first <= end }.minByOrNull { it.first } ?: break
            steps.remove(next)
            now = next.first
            next.second()
        }
        now = end
    }

    private fun event(id: Int, category: Int, uid: Int) =
        router.onEvent(Ancs.event(byteArrayOf(id.toByte(), 0, category.toByte(), 1, uid.toByte(), 0, 0, 0))!!)

    private fun attribute(id: Int, value: String): ByteArray {
        val b = value.toByteArray()
        return byteArrayOf(id.toByte(), b.size.toByte(), (b.size shr 8).toByte()) + b
    }

    /** The phone's answer, in packets of [packet] bytes: names and marks of several bytes get cut in two. */
    private fun tells(uid: Int, app: String, title: String, message: String = "", packet: Int = 20) {
        val bytes = byteArrayOf(0, uid.toByte(), 0, 0, 0) + attribute(0, app) + attribute(1, title) + attribute(2, "") +
            attribute(3, message) + attribute(5, "20261230T090000")
        bytes.toList().chunked(packet).forEach { part -> reply.add(part.toByteArray(), now)?.let(router::onReply) }
    }

    private fun line(ringing: Boolean = false, active: Boolean = false) =
        HandsFreeState(connected = true, ringing = ringing, active = active, soundHere = active).let { atLine = it; both() }

    private val hanako = PhoneCaller("山田花子")

    @Test fun aRingShowsTheNameAndComesIntoViewOnce() {
        line()
        event(Ancs.EVENT_ADDED, Ancs.CATEGORY_INCOMING_CALL, 7)
        assertArrayEquals(Ancs.askAttributes(7), asked.single())
        assertTrue(faces.isEmpty())
        tells(7, NoticeApp.IPHONE_PHONE, "山田花子")
        line(ringing = true)
        assertEquals(CallFace.Ringing(hanako, canAnswer = true), faces.last())
        assertEquals(1, arrivals.count { it == CallArrival.Step.COMES })
    }

    @Test fun fromTheRingOverTheTalkToTheEnd() {
        line()
        event(Ancs.EVENT_ADDED, Ancs.CATEGORY_INCOMING_CALL, 7); tells(7, NoticeApp.IPHONE_PHONE, "山田花子")
        line(ringing = true)
        pass(5_000)
        line(active = true)
        event(Ancs.EVENT_REMOVED, Ancs.CATEGORY_INCOMING_CALL, 7)
        assertEquals(CallFace.Talking(hanako, since = 5_000, muted = false), faces.last())
        pass(60_000)
        line()
        assertEquals(CallFace.Ended(hanako, 60_000), faces.last())
        pass(CallFaces.ENDED_MS)
        assertNull(faces.last())
        assertEquals(listOf(CallArrival.Step.COMES, CallArrival.Step.ENDS), arrivals.filter { it != CallArrival.Step.NONE })
    }

    @Test fun declinedOnThePhoneTheCardGoes() {
        event(Ancs.EVENT_ADDED, Ancs.CATEGORY_INCOMING_CALL, 7); tells(7, NoticeApp.IPHONE_PHONE, "山田花子")
        event(Ancs.EVENT_REMOVED, Ancs.CATEGORY_INCOMING_CALL, 7)
        assertNull(faces.last())
        assertEquals(CallArrival.Step.ENDS, arrivals.last())
    }

    @Test fun theLinkGoingAwayEndsTheRing() {
        event(Ancs.EVENT_ADDED, Ancs.CATEGORY_INCOMING_CALL, 7); tells(7, NoticeApp.IPHONE_PHONE, "山田花子")
        router.reset()
        assertNull(faces.last())
    }

    @Test fun aMessageDuringTheRingIsNewsAndLeavesTheCard() {
        event(Ancs.EVENT_ADDED, Ancs.CATEGORY_INCOMING_CALL, 7); tells(7, NoticeApp.IPHONE_PHONE, "山田花子")
        val shown = faces.toList()
        event(Ancs.EVENT_ADDED, 4, 8); tells(8, "com.example.chat", "佐藤", "夕食は7時でいい？\nまた連絡します", packet = 3)
        pass(AncsRouter.NAME_WAIT_MS)
        assertEquals("佐藤" to "夕食は7時でいい？", news.single().let { it.title to it.message })
        assertEquals(shown, faces)
    }
}
