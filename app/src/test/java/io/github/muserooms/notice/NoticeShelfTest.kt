package io.github.muserooms.notice

import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.notice.iphone.toNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The iPhone notices on screen: newest first, two at most. */
class NoticeShelfTest {
    private fun n(uid: Int, title: String = "t$uid") = PhoneNotice(uid, "a.b", "App", title, "").toNotice()

    @Test fun keepsTheNewestTwoNewestFirst() {
        val shelf = NoticeShelf()
        shelf.add(n(1)); shelf.add(n(2)); shelf.add(n(3))
        assertEquals(listOf(3, 2), shelf.shown.map { it.id.key.toInt() })
    }

    @Test fun aNoticeSentAgainReplacesItself() {
        val shelf = NoticeShelf()
        shelf.add(n(1)); shelf.add(n(2)); shelf.add(n(1, "again"))
        assertEquals(listOf(1, 2), shelf.shown.map { it.id.key.toInt() })
        assertEquals("again", shelf.shown.first().title)
    }

    @Test fun removesOneAndSaysWhetherItWasShown() {
        val shelf = NoticeShelf()
        shelf.add(n(1)); shelf.add(n(2))
        assertTrue(shelf.remove(iPhoneNoticeId(2)))
        assertFalse(shelf.remove(iPhoneNoticeId(9)))
        assertEquals(listOf(1), shelf.shown.map { it.id.key.toInt() })
        shelf.clear()
        assertTrue(shelf.shown.isEmpty())
    }
}
