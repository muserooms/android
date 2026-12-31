package io.github.muserooms.phone.calls

import io.github.muserooms.phone.PhoneCommands
import io.github.muserooms.phone.calls.PastCall.Kind
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CallHistoryTest {
    private val hour = 3_600_000L
    private val phone = listOf(
        PastCall(10 * hour, Kind.ANSWERED, "090-0000-1111"),
        PastCall(9 * hour, Kind.MISSED, "03-0000-2222"),
        PastCall(8 * hour, Kind.OUTGOING, "080-0000-3333"),
    )

    @Test fun aCallBothKnowComesOnceWithItsTalk() {
        val seen = PastCall(10 * hour + 20_000, Kind.ANSWERED, "+81 90-0000-1111", "Hanako", talkSeconds = 60, here = true)
        assertEquals(phone[0].copy(name = "Hanako", talkSeconds = 60, here = true), CallHistory.merge(phone, listOf(seen)).first())
        assertEquals(3, CallHistory.merge(phone, listOf(seen)).size)
    }

    @Test fun aCallSinceThePhoneConnectedIsAdded() {
        val since = PastCall(11 * hour, Kind.OUTGOING, "090-0000-1111")
        assertEquals(listOf(since) + phone, CallHistory.merge(phone, listOf(since)))
    }

    @Test fun thePhonesListIsRightAboutTheCallsItIsOldEnoughFor() {
        val seen = listOf(
            PastCall(9 * hour + 200_000, Kind.OUTGOING, "", "Hanako"),
            PastCall(8 * hour + 3_000, Kind.ANSWERED, "080-0000-3333", talkSeconds = 30),
        )
        assertEquals(phone.dropLast(1) + phone.last().copy(talkSeconds = 30), CallHistory.merge(phone, seen))
    }

    @Test fun aCallInAnotherAppIsKept() {
        val line = PastCall(9 * hour + 200_000, Kind.ANSWERED, "", "Hanako", app = "LINE")
        assertEquals(listOf(phone[0], line, phone[1], phone[2]), CallHistory.merge(phone, listOf(line)))
        assertEquals("LINE", CallHistory.merge(phone, listOf(line.copy(at = 9 * hour + 1_000)))[1].app)
    }

    @Test fun withoutThePhonesListAllThatWasSeenIsThere() {
        val seen = listOf(PastCall(8 * hour, Kind.OUTGOING, "080-0000-3333"), PastCall(8 * hour + 60_000, Kind.OUTGOING, "080-0000-3333"))
        assertEquals(seen.reversed(), CallHistory.merge(emptyList(), seen))
    }

    @Test fun picksByKindAndPerson() {
        val named = phone.map { if (it.kind == Kind.MISSED) it.copy(name = "山田 花子") else it }
        assertEquals(listOf(named[1]), CallHistory.pick(named, Kind.MISSED, ""))
        assertEquals(listOf(named[1]), CallHistory.pick(named, null, "山田さん"))
        assertEquals(listOf(named[2]), CallHistory.pick(named, null, "+81 80 0000 3333"))
        assertEquals(emptyList<PastCall>(), CallHistory.pick(named, Kind.OUTGOING, "山田"))
    }

    @Test fun tellsMuseOnlyWhatIsKnown() {
        val json = PhoneCommands.callsJson(phone, 1, ZoneOffset.UTC, 11 * hour)
        assertEquals(3, json.getInt("total"))
        val call = json.getJSONArray("calls").getJSONObject(0)
        assertEquals(1, json.getJSONArray("calls").length())
        assertEquals("1970-01-01 10:00", call.getString("time"))
        assertEquals(60, call.getInt("minutes_ago"))
        assertEquals("answered", call.getString("kind"))
        assertFalse(call.has("name") || call.has("talk_seconds") || call.has("app"))
    }
}
