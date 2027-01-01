package io.github.muserooms.notice.iphone

import io.github.muserooms.notice.NoticeApp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading an iPhone's ringing calls and notifications from Apple's notification service. */
class AncsTest {
    private fun attr(id: Int, value: String): ByteArray {
        val b = value.toByteArray(Charsets.UTF_8)
        return byteArrayOf(id.toByte(), b.size.toByte(), (b.size shr 8).toByte()) + b
    }

    private fun answer(uid: Int, app: String, title: String, message: String = "", subtitle: String = "", date: String = "") =
        byteArrayOf(0, uid.toByte(), (uid shr 8).toByte(), (uid shr 16).toByte(), (uid shr 24).toByte()) +
            attr(0, app) + attr(1, title) + attr(2, subtitle) + attr(3, message) + attr(5, date)

    private fun attrs(r: Ancs.Reply?) = r as Ancs.Attributes

    @Test fun readsANotificationEvent() {
        val e = Ancs.event(byteArrayOf(0, 0x1a, 1, 1, 0x34, 0x12, 0, 0))!!
        assertEquals(Ancs.EVENT_ADDED, e.id)
        assertEquals(0x1a, e.flags)
        assertEquals(Ancs.CATEGORY_INCOMING_CALL, e.category)
        assertEquals(0x1234, e.uid)
        assertNull(Ancs.event(byteArrayOf(0, 0, 1)))
    }

    @Test fun categoryOneRingsAndThePhoneAppsTwelveIsACallGoingOn() {
        assertTrue(Ancs.isRinging(1))
        assertFalse(Ancs.isRinging(12)) // answered, or made from the phone
        assertFalse(Ancs.isRinging(2)) // a missed call no longer rings
        assertTrue(Ancs.isTalking(12, NoticeApp.IPHONE_PHONE))
        assertFalse(Ancs.isTalking(12, "jp.example.callerid"))
        assertFalse(Ancs.isTalking(1, NoticeApp.IPHONE_PHONE))
        assertTrue(Ancs.mayBeCall(12))
        assertFalse(Ancs.mayBeCall(4))
    }

    @Test fun asksForEverythingAboutANotification() {
        // App, title (64), subtitle (64), message (500 = 0x01f4) and the phone's date.
        assertArrayEquals(byteArrayOf(0, 0x78, 0x56, 0x34, 0x12, 0, 1, 64, 0, 2, 64, 0, 3, 0xf4.toByte(), 0x01, 5),
            Ancs.askAttributes(0x12345678))
    }

    @Test fun asksForAnAppsName() {
        assertArrayEquals(byteArrayOf(1) + "a.b".toByteArray() + byteArrayOf(0, 0), Ancs.askAppName("a.b"))
    }

    @Test fun newsIsANewAudibleNotificationThatIsNotACall() {
        fun e(flags: Int, category: Int) = Ancs.Event(Ancs.EVENT_ADDED, flags, category, 1)
        assertTrue(Ancs.isNews(e(0x10, 4))) // a social message, important
        assertFalse(Ancs.isNews(e(Ancs.FLAG_PRE_EXISTING, 4))) // already there when the link opened
        assertFalse(Ancs.isNews(e(Ancs.FLAG_SILENT, 4)))
        assertFalse(Ancs.isNews(e(0, Ancs.CATEGORY_INCOMING_CALL)))
        assertFalse(Ancs.isNews(e(0, Ancs.CATEGORY_MISSED_CALL)))
        // Category 12 is asked about as a possible call, then shown as news if it is not one.
        assertFalse(Ancs.isNews(e(0, Ancs.CATEGORY_ACTIVE_CALL)))
    }

    @Test fun keepsOnlyTheFirstLineOfAMessage() {
        assertEquals("夕飯どうする？", Ancs.firstLine("  夕飯どうする？ \n帰りに寄るね"))
        assertEquals("", Ancs.firstLine("   "))
    }

    @Test fun readsAnAppNameAnswer() {
        val name = "LINE".toByteArray()
        val whole = byteArrayOf(1) + "jp.naver.line".toByteArray() + byteArrayOf(0, 0, name.size.toByte(), 0) + name
        val a = Ancs.Answer()
        assertNull(a.add(whole.copyOfRange(0, 6)))
        assertEquals(Ancs.AppName("jp.naver.line", "LINE"), a.add(whole.copyOfRange(6, whole.size)))
    }

    @Test fun putsASplitAnswerBackTogether() {
        val whole = answer(7, NoticeApp.IPHONE_PHONE, "090-1234-5678")
        val a = Ancs.Answer()
        // Twenty bytes at a time, as on a link with the smallest packets.
        val parts = whole.toList().chunked(20).map { it.toByteArray() }
        parts.dropLast(1).forEach { assertNull(a.add(it)) }
        val got = attrs(a.add(parts.last()))
        assertEquals(7, got.uid)
        assertEquals(NoticeApp.IPHONE_PHONE, got.app)
        assertEquals("090-1234-5678", got.title)
        // The next answer starts afresh.
        assertEquals("非通知", attrs(a.add(answer(8, NoticeApp.IPHONE_PHONE, "非通知"))).title)
        assertEquals("帰りに寄るね", attrs(a.add(answer(9, "jp.example.chat", "Alice", "帰りに寄るね"))).message)
        val full = attrs(a.add(answer(10, NoticeApp.IPHONE_PHONE, "山田", "", "携帯", "20261228T081500")))
        assertEquals("携帯", full.subtitle)
        assertEquals("20261228T081500", full.date)
    }

    @Test fun dropsWhatIsNotAnAttributeAnswer() {
        val a = Ancs.Answer()
        assertNull(a.add(byteArrayOf(5, 2, 3)))
        assertEquals("Alice", attrs(a.add(answer(1, "x", "Alice"))).title)
    }

    @Test fun aPartLongAfterTheLastStartsANewAnswer() {
        val whole = byteArrayOf(1) + "jp.naver.line".toByteArray() + byteArrayOf(0, 0, 4, 0) + "LINE".toByteArray()
        val a = Ancs.Answer()
        // The start of an answer whose rest was lost…
        assertEquals(null, a.add(whole.copyOfRange(0, 6), now = 1_000L))
        // …does not run into the next one, which comes much later.
        assertEquals(Ancs.AppName("jp.naver.line", "LINE"), a.add(whole, now = 5_000L))
    }

    @Test fun aRepeatedAttributeCountsOnce() {
        // id 0 twice, as a misbehaving phone might send: the count stops at the attributes asked for.
        val body = byteArrayOf(1) + "x".toByteArray() + byteArrayOf(0) + byteArrayOf(0, 1, 0, 'A'.code.toByte())
        assertEquals(Ancs.AppName("x", "A"), Ancs.Answer().add(body))
    }

    @Test fun aCutOffAnswerIsNeverTakenForWhole() {
        val whole = answer(7, "jp.example.chat", "Alice", "See you at the station")
        for (n in 1 until whole.size) assertNull("$n bytes", Ancs.Answer().add(whole.copyOf(n)))
        // Broken off by the link: the one after it reads as itself.
        val a = Ancs.Answer()
        a.add(whole.copyOf(30))
        a.reset()
        assertEquals("Bob", attrs(a.add(answer(8, "jp.example.chat", "Bob"))).title)
    }

    @Test fun aLengthBeyondThePacketWaitsForTheRest() {
        // The first attribute claims 65535 bytes.
        val lies = byteArrayOf(0, 1, 0, 0, 0, 0, -1, -1) + "x".toByteArray()
        val a = Ancs.Answer()
        assertNull(a.add(lies, now = 0L))
        assertEquals("Alice", attrs(a.add(answer(2, "x", "Alice"), now = 5_000L)).title)
    }

    @Test fun aHighNumberStaysTheSameNotification() {
        for (uid in listOf(-1, Int.MIN_VALUE, 0x80FF017F.toInt())) {
            val asked = Ancs.askAttributes(uid)
            assertEquals(uid, Ancs.event(byteArrayOf(0, 0, 4, 1) + asked.copyOfRange(1, 5))!!.uid)
            assertEquals(uid, attrs(Ancs.Answer().add(answer(uid, "x", "Alice"))).uid)
        }
    }
}
