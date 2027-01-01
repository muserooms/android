package io.github.muserooms.update

import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The days of a device that updates itself, in time that only passes when the test says so. */
class AutoUpdateTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val ticks = Channel<Unit>()
    private var wait = 0L
    private var time = LocalDateTime.of(2030, 1, 1, 12, 0)
    private var passed = 0L
    private var fails: Exception? = null
    private val checks = mutableListOf<LocalDateTime>()
    private val updates = mutableListOf<LocalDateTime>()
    private val room = object : AutoUpdate.Room {
        override var hour = 3
        override var doneDay: String? = null
        override fun now() = time
        override fun clock() = time.toInstant(ZoneOffset.UTC).toEpochMilli()
        override fun elapsed() = passed
        override suspend fun check() { checks += time; fails?.let { throw it } }
        override suspend fun update() { updates += time; fails?.let { throw it } }
        override fun note(text: String) = Unit
    }

    private fun start() = scope.launch { AutoUpdate(room) { wait = it; ticks.receive() }.run() }
    private fun pass(minutes: Int) {
        var left = minutes * 60_000L
        while (wait <= left) {
            left -= wait; passed += wait; time = time.plusNanos(wait * 1_000_000)
            check(ticks.trySend(Unit).isSuccess) { "it stopped" }
        }
    }

    @After
    fun done() = scope.cancel()

    @Test
    fun `it checks a few minutes after the start, then every six hours`() {
        start()
        pass(2)
        assertEquals(0, checks.size)
        pass(3)
        assertEquals(1, checks.size)
        pass(6 * 60)
        assertEquals(2, checks.size)
    }

    @Test
    fun `without a network it tries again in ten minutes, not in six hours`() {
        fails = IOException("no network")
        start()
        pass(3)
        fails = null
        pass(9)
        assertEquals(1, checks.size)
        pass(2)
        assertEquals(2, checks.size)
        pass(60)
        assertEquals(2, checks.size)
    }

    @Test
    fun `it installs once a day at the owner's hour`() {
        start()
        pass(3 * 24 * 60)
        assertEquals(listOf(2, 3, 4), updates.map { it.dayOfMonth })
        assertTrue(updates.toString(), updates.all { it.hour == 3 && it.minute < 2 })
    }

    @Test
    fun `switched off it only checks`() {
        room.hour = UpdateTimes.OFF
        start()
        pass(24 * 60)
        assertTrue(updates.isEmpty())
        assertEquals(4, checks.size)
    }

    @Test
    fun `a download that broke off is tried again while the hour lasts, then the next day`() {
        time = LocalDateTime.of(2030, 1, 1, 2, 50)
        start()
        fails = IOException("broke off")
        pass(24 * 60)
        assertTrue("${updates.size} tries", updates.size in 5..6)
        assertTrue(updates.all { it.hour == 3 && it.dayOfMonth == 1 })
        fails = null
        pass(60)
        assertEquals("2030-01-02", room.doneDay)
    }

    /** Such as a release that does not fit: it would be no better ten minutes later. */
    @Test
    fun `another failure waits for the next day`() {
        time = LocalDateTime.of(2030, 1, 1, 2, 50)
        start()
        pass(5)
        fails = IllegalStateException("not for this device")
        pass(120)
        assertEquals(1, updates.size)
    }

    @Test
    fun `a restart in the hour does not install again`() {
        time = LocalDateTime.of(2030, 1, 1, 3, 10)
        room.doneDay = "2030-01-01"
        start()
        pass(40)
        assertTrue(updates.isEmpty())
    }
}
