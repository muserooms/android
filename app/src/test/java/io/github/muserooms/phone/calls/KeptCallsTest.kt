package io.github.muserooms.phone.calls

import io.github.muserooms.notice.NoticeApp
import io.github.muserooms.notice.iphone.PhoneNotice
import org.junit.Assert.assertEquals
import org.junit.Test

/** A call kept in the log comes back in the call history as it was. */
class KeptCallsTest {
    private fun notice(app: String, appName: String, title: String) = PhoneNotice(1, app, appName, title, "", "")

    private fun back(call: CallRecord) = call.toEntry().toPastCall()

    @Test fun anAnsweredCallKeepsItsLengthAndPlace() = assertEquals(
        PastCall(5L, PastCall.Kind.ANSWERED, "090-0000-0001", "Hanako", talkSeconds = 61, here = true),
        back(CallRecord(5L, notice(NoticeApp.IPHONE_PHONE, "Phone", "Hanako"), "090-0000-0001", CallRecord.Outcome.ANSWERED, true, 61_900L)))

    @Test fun everyOutcomeHasItsKind() = assertEquals(
        listOf(PastCall.Kind.ANSWERED, PastCall.Kind.MISSED, PastCall.Kind.OUTGOING, PastCall.Kind.UNKNOWN),
        CallRecord.Outcome.entries.map { back(CallRecord(0L, null, "", it)).kind })

    @Test fun anotherAppsCallNamesTheApp() {
        assertEquals("Chat", back(CallRecord(0L, notice("com.example.chat", "Chat", "Taro"), "", CallRecord.Outcome.UNKNOWN)).app)
        assertEquals("com.example.chat", back(CallRecord(0L, notice("com.example.chat", "", "Taro"), "", CallRecord.Outcome.UNKNOWN)).app)
    }

    @Test fun aCallOnlyTheHandsFreeConnectionSawIsKeptAsACall() {
        val entry = CallRecord(0L, null, "090-0000-0001", CallRecord.Outcome.NOT_ANSWERED).toEntry()
        assertEquals(true, entry.call)
        assertEquals(PastCall(0L, PastCall.Kind.MISSED, "090-0000-0001"), entry.toPastCall())
    }
}
