package io.github.muserooms.notice

import io.github.muserooms.phone.PhoneCaller
import io.github.muserooms.phone.PhoneCalls
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * From what an iPhone sends to what the screen gets, with the bytes as in Apple's "Notification Center Service (ANCS)
 * Specification": an event is id, flags, category, count and a four-byte number; an answer is the command, the number
 * and, for each attribute, its id, a two-byte length and the text. Little-endian throughout.
 */
class AncsDeliveryTest {
    private val bench = AncsBench()
    private val phone = bench.phone
    private val clock = bench.clock

    /** A chat message, number 0x01020304, from 佐藤: 夕飯は？ */
    private val message = bytes(
        0, 4, 3, 2, 1,
        0, 15, 0, "jp.example.chat",
        1, 6, 0, 0xE4, 0xBD, 0x90, 0xE8, 0x97, 0xA4,
        2, 0, 0,
        3, 12, 0, 0xE5, 0xA4, 0x95, 0xE9, 0xA3, 0xAF, 0xE3, 0x81, 0xAF, 0xEF, 0xBC, 0x9F,
        5, 15, 0, "20261228T090000",
    )
    private val chatName = bytes(1, "jp.example.chat", 0, 0, 4, 0, "Chat")

    private fun FakeAncsGatt.tellsOfMessage(flags: Int = 0) = notifies(0, flags, 4, 1, 4, 3, 2, 1)
    /** A short message, all in one packet. */
    private fun FakeAncsGatt.answersFor(number: Int, title: String, date: String = "20261228T090000") =
        answers(0, number, 0, 0, 0, 0, 15, 0, "jp.example.chat", 1, title.length, 0, title, 2, 0, 0, 3, 2, 0, "Hi", 5, 15, 0, date)

    /** The iPhone is here, and the app's name is known. */
    private fun readyWithName(): FakeAncsGatt {
        val g = bench.ready()
        g.answers(chatName)
        return g
    }

    @Test fun aMessageIsAskedForAndShownWithItsAppsName() {
        val g = bench.ready()
        g.tellsOfMessage()
        // Command 0, the number, app, title and subtitle up to 64 bytes, message up to 500, date.
        assertArrayEquals(bytes(0, 4, 3, 2, 1, 0, 1, 64, 0, 2, 64, 0, 3, 0xF4, 1, 5), g.commands.single())
        g.confirmsCommand()
        g.answers(message)
        assertArrayEquals(bytes(1, "jp.example.chat", 0, 0), g.commands.last())
        assertEquals(2, g.commands.size)
        g.confirmsCommand()
        g.answers(chatName)
        assertEquals(PhoneNotice(0x01020304, "jp.example.chat", "Chat", "佐藤", "夕飯は？", "夕飯は？", "", "20261228T090000", 4),
            bench.news.single())
    }

    @Test fun aMessageCutAnywhereReadsTheSame() {
        // Every place, so also in the middle of a character, a length and the number.
        for (cut in 1 until message.size) {
            val b = AncsBench()
            val g = b.ready()
            g.answers(chatName)
            g.tellsOfMessage()
            g.answers(message.copyOfRange(0, cut))
            assertEquals("cut at $cut", 0, b.news.size)
            b.clock.pass(30)
            g.answers(message.copyOfRange(cut, message.size))
            assertEquals("cut at $cut", "佐藤" to "夕飯は？", b.news.single().let { it.title to it.body })
        }
    }

    @Test fun aMessageInTheSmallestPacketsReadsTheSame() {
        val g = readyWithName()
        g.tellsOfMessage()
        message.toList().chunked(20).forEach { g.answers(it.toByteArray()); clock.pass(15) }
        assertEquals("夕飯は？", bench.news.single().message)
    }

    @Test fun twoAtOnceAreAskedForOneByOneAndBothShown() {
        val g = bench.ready()
        g.notifies(0, 0, 4, 1, 1, 0, 0, 0)
        g.notifies(0, 0, 4, 2, 2, 0, 0, 0)
        assertEquals(listOf(1), g.commands.map { it[1].toInt() })
        g.confirmsCommand()
        assertEquals(listOf(1, 2), g.commands.map { it[1].toInt() })
        g.answersFor(1, "Sato")
        g.confirmsCommand()
        g.answersFor(2, "Kato")
        g.confirmsCommand()
        // The name of the app they share is asked for once.
        assertEquals(3, g.commands.size)
        assertEquals(emptyList<PhoneNotice>(), bench.news)
        g.answers(chatName)
        assertEquals(listOf("Sato" to "Chat", "Kato" to "Chat"), bench.news.map { it.title to it.appName })
        // Known from now on.
        g.notifies(0, 0, 4, 3, 3, 0, 0, 0)
        g.answersFor(3, "Mori")
        assertEquals(4, g.commands.size)
        assertEquals("Mori" to "Chat", bench.news.last().let { it.title to it.appName })
    }

    @Test fun aWriteThatIsNeverConfirmedDoesNotHoldUpTheNext() {
        val g = readyWithName()
        g.notifies(0, 0, 4, 1, 1, 0, 0, 0)
        g.notifies(0, 0, 4, 2, 2, 0, 0, 0)
        clock.pass(4_990)
        // Half of the first answer, and then nothing.
        g.answers(0, 1, 0, 0, 0, 0, 15, 0, "jp.exa")
        assertEquals(1, g.commands.size)
        clock.pass(10)
        assertEquals(listOf(1, 2), g.commands.map { it[1].toInt() })
        g.answersFor(2, "Kato")
        assertEquals(listOf("Kato"), bench.news.map { it.title })
        // A confirmation in time is the end of the wait for it.
        g.confirmsCommand()
        val notes = bench.notes.size
        clock.pass(60_000)
        assertEquals(notes, bench.notes.size)
    }

    @Test fun anAnswerThatNeverComesDoesNotHoldUpTheNext() {
        val g = readyWithName()
        g.notifies(0, 0, 4, 1, 1, 0, 0, 0)
        g.confirmsCommand()
        clock.pass(60_000)
        g.notifies(0, 0, 4, 2, 2, 0, 0, 0)
        g.answersFor(2, "Kato")
        assertEquals(listOf("Kato"), bench.news.map { it.title })
    }

    @Test fun aCommandTheStackIsTooBusyForIsWrittenAMomentLater() {
        val g = readyWithName()
        phone.busyFor = 2
        g.tellsOfMessage()
        clock.pass(999)
        assertEquals(0, g.commands.size)
        clock.pass(1)
        g.answers(message)
        assertEquals("佐藤", bench.news.single().title)
    }

    @Test fun moreNoticesWhileTheStackIsBusyDoNotCostTheFirstItsTries() {
        val g = readyWithName()
        phone.busy = true
        // An incoming call, and two messages right behind it.
        g.notifies(0, 2, 1, 1, 1, 0, 0, 0)
        g.notifies(0, 0, 4, 1, 2, 0, 0, 0)
        g.notifies(0, 0, 4, 2, 3, 0, 0, 0)
        clock.pass(400)
        phone.busy = false
        clock.pass(100)
        g.confirmsCommand()
        g.confirmsCommand()
        assertEquals(listOf(1, 2, 3), g.commands.map { it[1].toInt() })
    }

    @Test fun whatWaitedForTheOldLinkIsNotWrittenToTheNew() {
        val g = readyWithName()
        phone.busyFor = 1
        g.tellsOfMessage()
        g.breaks()
        clock.pass(60_000)
        phone.link.becomesReady()
        assertEquals(0, phone.link.commands.size)
        phone.link.tellsOfMessage()
        assertEquals(1, phone.link.commands.size)
    }

    @Test fun aCommandThatIsNeverTakenIsSkippedForTheNext() {
        val g = readyWithName()
        phone.busyFor = 3
        g.tellsOfMessage()
        clock.pass(1_000)
        g.notifies(0, 0, 4, 1, 2, 0, 0, 0)
        assertEquals(listOf(2), g.commands.map { it[1].toInt() })
        g.answersFor(2, "Kato")
        assertEquals("Kato", bench.news.single().title)
    }

    @Test fun oneThePhoneRemovesGoesFromTheScreen() {
        val g = readyWithName()
        g.tellsOfMessage()
        g.answers(message)
        assertEquals(0x01020304, bench.news.single().uid)
        g.notifies(2, 0, 4, 0, 4, 3, 2, 1)
        assertEquals(listOf(0x01020304), bench.gone)
    }

    @Test fun oneRemovedBeforeItsAnswerOrItsAppsNameIsNeverShown() {
        val g = bench.ready()
        g.tellsOfMessage()
        g.notifies(2, 0, 4, 0, 4, 3, 2, 1)
        g.answers(message)
        g.notifies(0, 0, 4, 1, 2, 0, 0, 0)
        g.answersFor(2, "Kato")
        g.notifies(2, 0, 4, 0, 2, 0, 0, 0)
        g.answers(chatName)
        clock.pass(60_000)
        assertEquals(emptyList<PhoneNotice>(), bench.news)
    }

    @Test fun aModifiedOneIsNotShownASecondTime() {
        val g = readyWithName()
        g.tellsOfMessage()
        g.confirmsCommand()
        g.answers(message)
        g.notifies(1, 0, 4, 1, 4, 3, 2, 1)
        assertEquals(1, g.commands.size)
        assertEquals(1, bench.news.size)
        assertEquals(emptyList<Int>(), bench.gone)
    }

    @Test fun withoutItsAppsNameItIsShownAfterThreeSeconds() {
        val g = bench.ready()
        g.tellsOfMessage()
        g.answers(message)
        clock.pass(2_999)
        assertEquals(0, bench.news.size)
        clock.pass(1)
        assertEquals("" to "佐藤", bench.news.single().let { it.appName to it.title })
        // The name, late, is for the next one.
        g.answers(chatName)
        assertEquals(1, bench.news.size)
    }

    @Test fun aLinkThatBreaksInTheMiddleOfAnAnswerLosesNothing() {
        val first = readyWithName()
        first.tellsOfMessage()
        first.answers(message.copyOfRange(0, 40))
        first.breaks()
        clock.pass(10_000)
        val second = phone.link
        second.becomesReady()
        // The unconfirmed write of the first link does not count here.
        second.tellsOfMessage(flags = 4)
        assertEquals(1, second.commands.size)
        second.answers(message)
        assertEquals("佐藤" to "夕飯は？", bench.news.single().let { it.title to it.body })
        clock.pass(60_000)
        assertEquals(1, bench.news.size)
    }

    @Test fun aCallShowsWhoCallsUntilItIsOver() {
        val g = bench.ready()
        g.notifies(0, 2, 1, 1, 7, 0, 0, 0)
        g.answers(0, 7, 0, 0, 0, 0, 21, 0, "com.apple.mobilephone", 1, 6, 0, 0xE4, 0xBD, 0x90, 0xE8)
        assertEquals(emptyList<PhoneCalls>(), bench.calls)
        g.answers(0x97, 0xA4, 2, 6, 0, "mobile", 3, 0, 0, 5, 0, 0)
        assertEquals(listOf(PhoneCalls(PhoneCaller("佐藤", "mobile"))), bench.calls)
        g.notifies(2, 2, 1, 0, 7, 0, 0, 0)
        assertEquals(PhoneCalls(), bench.calls.last())
    }

    @Test fun theLogNamesNobody() {
        val g = bench.ready()
        g.tellsOfMessage()
        g.answers(message)
        g.confirmsCommand()
        g.answers(chatName)
        g.notifies(0, 2, 1, 1, 7, 0, 0, 0)
        g.answers(0, 7, 0, 0, 0, 0, 21, 0, "com.apple.mobilephone", 1, 4, 0, "Sato", 2, 0, 0, 3, 0, 0, 5, 0, 0)
        clock.pass(60_000)
        assertEquals(1, bench.calls.size)
        assertEquals(1, bench.news.size)
        assertTrue("call ringing" in bench.notes)
        for (secret in listOf("佐藤", "夕飯", "Chat", "Sato", "jp.example", AncsBench.ADDRESS)) {
            assertTrue(secret, bench.notes.none { secret in it })
        }
    }
}
