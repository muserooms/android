package io.github.muserooms.phone.sound

import io.github.muserooms.muse.protocol.SecretSealer
import io.github.muserooms.phone.recording.CallRecordings
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CallTapeTest {
    @get:Rule val folder = TemporaryFolder()
    /** Not a cipher: only to see that everything goes through it. */
    private val sealer = object : SecretSealer {
        override fun seal(plain: ByteArray) = ByteArray(plain.size) { (-plain[it]).toByte() }
        override fun open(sealed: ByteArray) = seal(sealed)
    }
    private fun block(size: Int, value: Int) = ShortArray(size) { value.toShort() }

    @Test
    fun `both sides are heard together, whatever their block sizes`() {
        val mix = TapeMix()
        mix.caller(block(256, 100))
        assertArrayEquals(block(200, 105), mix.room(block(200, 5)))
        assertArrayEquals(block(56, 105) + block(144, 5), mix.room(block(200, 5)))
        mix.caller(block(10, 30_000))
        assertArrayEquals(block(10, 32_767), mix.room(block(10, 30_000)))
    }

    @Test
    fun `a caller ahead of the microphone does not fall further and further behind`() {
        val mix = TapeMix()
        repeat(100) { mix.caller(block(256, 1)) }
        assertEquals(TapeMix.MOST_WAITING, mix.room(block(16_000, 0)).count { it > 0 })
    }

    @Test
    fun `calls are kept for a day, the last few, whole`() {
        var now = 1_000_000_000_000L
        val kept = CallRecordings(folder.newFolder("calls"), sealer) { now }
        fun record(at: Long, vararg seconds: Int) = seconds.forEachIndexed { i, s ->
            kept.save(at, i, s, byteArrayOf(1, 2))
        }
        record(now, 480, 480, 5)
        record(now + 1, 1)
        assertEquals(listOf(965), kept.list().map { it.seconds })
        assertEquals(3, kept.list().single().parts.size)
        for (i in 1..CallRecordings.MOST) record(now + i * 60_000L, 30)
        assertEquals(CallRecordings.MOST, kept.list().size)
        assertTrue(kept.list().none { it.seconds == 965 })
        assertEquals(now + CallRecordings.MOST * 60_000L, kept.list().first().startedAt)
        now += CallRecordings.KEEP_MS + 60_000L * CallRecordings.MOST
        assertTrue(kept.list().isEmpty())
    }

    @Test
    fun `one call can be deleted with all its parts`() {
        val kept = CallRecordings(folder.newFolder("delete"), sealer)
        val now = System.currentTimeMillis()
        listOf(now - 9_000 to 0, now - 9_000 to 1, now to 0).forEach { (at, part) -> kept.save(at, part, 30, byteArrayOf(1, 2)) }
        assertTrue(kept.delete(now - 9_000))
        assertEquals(listOf(now), kept.list().map { it.startedAt })
        assertTrue(!kept.delete(now - 9_000))
    }

    @Test
    fun `the storage never has the sound itself`() {
        val dir = folder.newFolder("sealed")
        val kept = CallRecordings(dir, sealer)
        kept.save(System.currentTimeMillis(), 0, 30, byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(-1, -2, -3), dir.listFiles()!!.single().readBytes())
        assertArrayEquals(byteArrayOf(1, 2, 3), kept.read(kept.list().single().parts.single()))
    }

    @Test
    fun `deleting everything keeps the call that is being recorded`() {
        val now = 1_000_000_000_000L
        val kept = CallRecordings(folder.newFolder("calls"), sealer) { now }
        val before = now - 600_000
        val current = now - 500_000
        kept.save(before, 0, 60, byteArrayOf(1))
        kept.began(current)
        kept.save(current, 0, 480, byteArrayOf(1))
        kept.clear()
        // The rest of it is saved when the call ends.
        kept.save(current, 1, 20, byteArrayOf(1))
        kept.ended(current)
        assertEquals(listOf(current to 500), kept.list().map { it.startedAt to it.seconds })
        kept.clear()
        assertEquals(0, kept.list().size)
    }

    @Test
    fun `an app killed in a call leaves what was recorded so far`() {
        val dir = folder.newFolder("killed")
        val at = System.currentTimeMillis() - 600_000
        CallRecordings(dir, sealer).run {
            began(at)
            save(at, 0, 480, byteArrayOf(1))
            draft(at, 1, 30, byteArrayOf(2))
            draft(at, 1, 60, byteArrayOf(3))
            // Not a recording yet while the call goes on.
            assertEquals(listOf(480), list().map { it.seconds })
            assertEquals(2, dir.listFiles()!!.size)
        }
        File(dir, "$at-1-90.draft.tmp").writeBytes(byteArrayOf(9))
        val after = CallRecordings(dir, sealer)
        assertEquals(listOf(540), after.list().map { it.seconds })
        assertArrayEquals(byteArrayOf(3), after.read(after.list().single().parts.last()))
        assertEquals(2, dir.listFiles()!!.size)
    }

    @Test
    fun `a part that is whole leaves no draft`() {
        val dir = folder.newFolder("whole")
        val kept = CallRecordings(dir, sealer)
        val at = System.currentTimeMillis()
        kept.began(at)
        kept.draft(at, 0, 30, byteArrayOf(1))
        kept.save(at, 0, 45, byteArrayOf(2))
        kept.ended(at)
        assertEquals(listOf(45), kept.list().map { it.seconds })
        assertEquals(1, dir.listFiles()!!.size)
    }
}
