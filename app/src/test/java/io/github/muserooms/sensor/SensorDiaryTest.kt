package io.github.muserooms.sensor

import io.github.muserooms.FakeSealer
import io.github.muserooms.base.SealedFile
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SensorDiaryTest {
    @get:Rule val disk = TemporaryFolder()
    private val sealer = FakeSealer()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val minute = 60_000L

    private var on = true
    private var time = 1_000 * minute
    private var installed = 0L
    /** Runs while the sensors are read. */
    private var meanwhile = {}
    private var measured = 0
    private val source = object : SensorDiary.Source {
        override val logging get() = on
        override fun clock() = time
        override fun installedAt() = installed
        override suspend fun measure(): SensorReading { measured++; meanwhile(); return at(time) }
    }

    private fun at(ms: Long) = SensorReading(ms, 80, 50, "near", -60)
    private val sealed get() = disk.root.resolve("log")
    private fun file() = SealedFile(sealed, disk.root.resolve("plain"), sealer)
    private fun kept() = file().read()?.lines().orEmpty().map { it.substringBefore(",").toLong() / minute }
    private fun keptBefore(vararg minutes: Long) =
        file().write(SensorLog().apply { minutes.forEach { add(at(it * minute)) } }.toText())

    /** The waits asked for, in minutes. [pass] lets the one going on end. */
    private val waits = mutableListOf<Long>()
    private val ticks = Channel<Unit>()
    private fun diary() = SensorDiary(file(), scope, source) { waits += it / minute; ticks.receive() }.also { it.start() }
    private fun pass() { time += waits.last() * minute; check(ticks.trySend(Unit).isSuccess) { "nothing waits" } }
    private fun SensorDiary.count() = runBlocking { lines(SensorLog.LIGHT, ZoneOffset.UTC).size }

    @After
    fun done() = scope.cancel()

    @Test
    fun `it measures a minute after the first start, then every ten`() {
        diary()
        assertEquals(0, measured)
        pass(); pass()
        assertEquals(listOf(1L, 10L, 10L), waits)
        assertEquals(listOf(1_001L, 1_011L), kept())
    }

    @Test
    fun `a restart waits out what is left of the ten minutes`() {
        keptBefore(996)
        val diary = diary()
        assertEquals(listOf(6L), waits)
        assertEquals(1, diary.count())
        pass()
        assertEquals(listOf(996L, 1_006L), kept())
    }

    @Test
    fun `off, nothing is measured, and on again it goes on`() {
        on = false
        val diary = diary()
        assertTrue(waits.isEmpty())
        on = true; diary.follow()
        pass()
        assertEquals(1, measured)
        on = false; diary.follow()
        assertFalse("nothing waits any more", ticks.trySend(Unit).isSuccess)
    }

    @Test
    fun `switched off while the sensors are read, the reading is not kept`() {
        val diary = diary()
        meanwhile = { on = false }
        pass()
        assertEquals(1, measured)
        assertEquals(0, diary.count())
        assertFalse(sealed.exists())
    }

    @Test
    fun `after a power cut nothing is kept or dropped until the clock is right`() {
        keptBefore(990)
        installed = 900 * minute
        time = 5 * minute
        val diary = diary()
        pass()
        assertEquals(listOf(990L), kept())
        time = 1_000 * minute
        pass()
        assertEquals(listOf(990L, 1_010L), kept())
        assertEquals(2, diary.count())
    }

    /** Android Keystore can be busy at the start. */
    @Test
    fun `a log that cannot be read at first is taken up later, not written over`() {
        keptBefore(990)
        sealer.busy = true
        val diary = diary()
        assertEquals(0, diary.count())
        pass()
        sealer.busy = false
        assertEquals(listOf(990L), kept())
        pass()
        assertEquals(listOf(990L, 1_001L, 1_011L), kept())
        assertEquals(3, diary.count())
    }

    @Test
    fun `one failure does not end it`() {
        val diary = diary()
        meanwhile = { error("no sensor") }
        pass()
        meanwhile = {}
        pass()
        assertEquals(1, diary.count())
    }

    @Test
    fun `what is older than a day is not told`() {
        keptBefore(990)
        val diary = diary()
        time += SensorLog.KEEP_MS
        assertEquals(0, diary.count())
    }

    @Test
    fun `forgetting takes the file too`() {
        keptBefore(990)
        val diary = diary()
        runBlocking { diary.forget() }
        assertEquals(0, diary.count())
        assertFalse(sealed.exists())
    }
}
