package io.github.muserooms.files

import io.github.muserooms.assertRefused
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Files from Muse's VM: whole and unchanged, or not at all. */
class VmDownloadTest {
    private companion object { const val MIB = 1024 * 1024 }

    private var file = ByteArray(150_000) { it.toByte() }
    private var free = 100L * MIB
    private val out = ByteArrayOutputStream()
    private val asked = mutableListOf<String>()

    private fun reply(status: Int, range: String?, vararg parts: ByteArray): VmDownload.Reply {
        val left = ArrayDeque(parts.toList())
        return VmDownload.Reply(status, range) { left.removeFirstOrNull() }
    }

    /** The part of [file] that [range] asks for, in two pieces. */
    private fun part(range: String): VmDownload.Reply {
        val (from, to) = range.removePrefix("bytes=").split('-').map(String::toInt)
        val end = minOf(to + 1, file.size)
        return reply(206, "bytes $from-${end - 1}/${file.size}", file.copyOfRange(from, from + 1), file.copyOfRange(from + 1, end))
    }

    private fun receive(max: Int = MIB, answer: (part: Int, range: String) -> VmDownload.Reply = { _, range -> part(range) }) = runBlocking {
        VmDownload.receive(max, { free }, out) { range, _, consume -> asked += range; consume(answer(asked.size, range)) }
    }

    @Test fun aLargeFileComesInParts() {
        assertEquals(file.size.toLong(), receive())
        assertArrayEquals(file, out.toByteArray())
        assertEquals(listOf("bytes=0-65535", "bytes=65536-131071", "bytes=131072-196607"), asked)
    }

    @Test fun aVmWithoutPartsSendsItWhole() {
        assertEquals(file.size.toLong(), receive { _, _ -> reply(200, null, file) })
        assertArrayEquals(file, out.toByteArray())
        assertEquals(1, asked.size)
    }

    @Test fun aFileRewrittenMeanwhileIsNotMixed() {
        assertRefused("changed") { receive { n, range -> if (n == 2) file = ByteArray(140_000); part(range) } }
    }

    @Test fun anotherPartThanTheOneAskedForIsRefused() {
        assertRefused("changed") { receive { n, range -> part(if (n == 2) "bytes=0-65535" else range) } }
        assertRefused("download_failed") { receive { _, _ -> reply(206, null, file) } }
        assertRefused("download_failed") { receive { _, _ -> reply(206, "bytes */150000", file) } }
    }

    @Test fun aFileCutOffIsNotTakenForWhole() {
        assertRefused("download_failed") { receive { n, range -> if (n == 3) reply(206, "bytes 131072-149999/150000") else part(range) } }
    }

    @Test fun aLinkThatFallsBackToTheWholeFileInTheMiddleIsRefused() {
        assertRefused("download_failed") { receive { n, range -> if (n == 2) reply(200, null, file) else part(range) } }
    }

    @Test fun nothingTooLargeIsWritten() {
        assertRefused("too_large") { receive(max = 100_000) }
        assertEquals(0, out.size())
        // Without a size given first, it stops on the way.
        assertRefused("too_large") { receive(max = 100_000) { _, _ -> reply(200, null, ByteArray(90_000), ByteArray(90_000)) } }
        assertEquals(90_000, out.size())
    }

    @Test fun aFullStorageStopsIt() {
        free = 32L * MIB
        assertRefused("no_space") { receive() }
        assertRefused("no_space") { receive { _, _ -> reply(200, null, file) } }
        assertEquals(0, out.size())
    }

    @Test fun aMissingOrEmptyFileIsSaid() {
        assertRefused("not_found") { receive { _, _ -> reply(404, null) } }
        assertRefused("download_failed") { receive { _, _ -> reply(500, null) } }
        assertRefused("download_failed") { receive { _, range -> if (range.startsWith("bytes=0-")) part(range) else reply(416, null) } }
        assertRefused("empty") { receive { _, _ -> reply(200, null) } }
    }

    @Test fun aPathStaysOnePath() {
        assertEquals("workspace/a%20b%3Fx%3D1%23.mp4", VmDownload.encode("workspace/a b?x=1#.mp4"))
        assertEquals("%E9%83%A8%E5%B1%8B.png", VmDownload.encode("部屋.png"))
    }
}
