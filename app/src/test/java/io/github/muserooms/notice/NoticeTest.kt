package io.github.muserooms.notice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an iPhone sends, in its own numbers and names: nobody but Apple changes them. */
class NoticeTest {
    @Test fun applesCategoriesByTheirNumbers() {
        val words = listOf("other", "incoming_call", "missed_call", "voicemail", "social", "schedule", "email", "news",
            "health_and_fitness", "business_and_finance", "location", "entertainment", "active_call")
        assertEquals(words, (0..12).map { NoticeKind.ofApple(it).word })
        for (unknown in listOf(-1, 13, 255)) assertEquals(NoticeKind.OTHER, NoticeKind.ofApple(unknown))
    }

    @Test fun aLogOfAnOlderVersionHasTheNumbers() {
        val log = NoticeLog().apply { load("""[{"at":1000,"app":"com.example.chat","category":4},{"at":1000,"app":"com.example.mail","category":6}]""", 2000) }
        assertEquals(listOf(NoticeKind.SOCIAL, NoticeKind.EMAIL), log.entries.map { it.kind })
    }

    @Test fun whatThePhoneAppSaysIsAboutACall() {
        assertTrue(CallNotice.isOne("com.apple.mobilephone", NoticeKind.OTHER, "Hanako"))
        assertFalse(CallNotice.isOne("com.example.chat", NoticeKind.OTHER, "Hanako"))
    }
}
