package io.github.muserooms.phone.contacts

import io.github.muserooms.music.FakeSteps
import org.junit.Assert.assertEquals
import org.junit.Test

class ContactsCopyTest {
    private class FakeBook : ContactsCopy.Book {
        override var idle = true
        override var undecided = false
        var fails = false
        val asked = mutableListOf<String>()
        private fun ask(what: String): Boolean { asked += what; if (fails) error("hidden from this app"); return true }
        override fun allow() = ask("allow")
        override fun connect() = ask("connect")
    }
    private val steps = FakeSteps()
    private val copy = ContactsCopy(steps)
    private val book = FakeBook()

    /** The owner of the phone may allow it only after the first time. */
    @Test fun aPhoneThatRefusesIsAskedThreeTimes() {
        copy.from(book)
        steps.pass(4_000)
        assertEquals(0, book.asked.size)
        steps.pass(1_000)
        assertEquals(listOf("connect"), book.asked)
        steps.pass(1_000_000)
        assertEquals(3, book.asked.size)
    }

    @Test fun aNewPhoneIsAllowedFirst() {
        book.undecided = true
        copy.from(book)
        steps.pass(5_000)
        assertEquals(listOf("allow"), book.asked)
    }

    @Test fun onceItCopiesItIsLeftAlone() {
        copy.from(book)
        steps.pass(5_000)
        book.idle = false
        steps.pass(1_000_000)
        assertEquals(1, book.asked.size)
    }

    @Test fun aPhoneThatWentAwayIsNotAsked() {
        val next = FakeBook()
        copy.from(book)
        steps.pass(5_000)
        copy.from(next)
        steps.pass(1_000_000)
        assertEquals(1, book.asked.size)
        assertEquals(3, next.asked.size)
        copy.from(next); copy.from(null)
        steps.pass(1_000_000)
        assertEquals(3, next.asked.size)
    }

    @Test fun anAndroidWithoutItDoesNoHarm() {
        book.fails = true
        copy.from(book)
        steps.pass(1_000_000)
        assertEquals(3, book.asked.size)
    }
}
