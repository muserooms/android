package io.github.muserooms.files

import io.github.muserooms.assertRefused
import io.github.muserooms.link.FakeMuse
import io.github.muserooms.link.closedSession
import java.io.File
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What a file from Muse's VM leaves on the storage, and that only one comes at a time. */
class VmFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun aSecondFileIsRefusedWhileOneComes() {
        runBlocking {
            VmFiles.alone { assertRefused("busy") { runBlocking { VmFiles.alone(turnMs = 50) { } } } }
            assertEquals("free again", 1, VmFiles.alone { 1 })
        }
    }

    @Test
    fun `files sent at the same time come one after the other`() = runBlocking {
        val seen = mutableListOf<String>()
        coroutineScope {
            for (name in listOf("first", "second", "third")) launch { VmFiles.alone { seen += name; delay(20); seen += name } }
        }
        assertEquals(listOf("first", "first", "second", "second", "third", "third"), seen)
    }

    @Test fun aFailureLetsTheNextOneIn() = runBlocking {
        runCatching { VmFiles.alone { error("lost link") } }
        assertEquals(1, VmFiles.alone { 1 })
    }

    @Test fun aFailedDownloadLeavesNothingAndClearsOldLeftovers() = runBlocking {
        val old = File(temp.root, ".incoming-1.mp4").apply { writeText("half"); setLastModified(System.currentTimeMillis() - 2 * 60 * 60_000L) }
        val fresh = File(temp.root, ".incoming-2.mp4").apply { writeText("being unpacked") }
        val kept = File(temp.root, "day.mp4").apply { writeText("the room") }
        assertTrue(runCatching { VmFiles.fetch(VmFiles.on(closedSession()), "workspace/room.mp4", 1_000, temp.root, "mp4") }.isFailure)
        assertFalse(old.exists())
        assertEquals(setOf(fresh, kept), temp.root.listFiles()!!.toSet())
    }

    private val film = ByteArray(200_000) { (it * 31).toByte() }

    /** The VM's answer to one part of [film], as its file server gives it. */
    private fun part(asked: FakeMuse.Asked): FakeMuse.Reply {
        val (from, to) = Regex("bytes=(\\d+)-(\\d+)").matchEntire(asked.headers.getValue("range"))!!.destructured.let { (a, b) -> a.toInt() to minOf(b.toInt(), film.size - 1) }
        return FakeMuse.Reply(206, film.copyOfRange(from, to + 1), mapOf("content-range" to "bytes $from-$to/${film.size}"), pieces = 3)
    }

    @Test fun aFileComesWholeInPartsOverTheLink() = FakeMuse(answer = ::part).use { muse ->
        val got = runBlocking { VmFiles.fetch(VmFiles.on(muse.session), "workspace/部屋 1.mp4", 1_000_000, temp.root, "mp4") }
        assertEquals(film.size.toLong(), got.size)
        assertArrayEquals(film, got.file.readBytes())
        assertEquals(4, muse.asked.size)
        assertEquals(setOf("/fs/raw/workspace/%E9%83%A8%E5%B1%8B%201.mp4"), muse.asked.map { it.path }.toSet())
    }

    @Test fun whatMuseDoesNotHaveOrBreaksOffLeavesNothing() {
        var parts = 0
        for ((code, answer) in listOf<Pair<String, (FakeMuse.Asked) -> FakeMuse.Reply>>(
            "not_found" to { _ -> FakeMuse.Reply(404, "") },
            "download_failed" to { a -> if (++parts == 1) part(a) else FakeMuse.Reply(500, "") },
        )) {
            FakeMuse(answer = answer).use { muse ->
                assertRefused(code) { runBlocking { VmFiles.fetch(VmFiles.on(muse.session), "room.mp4", 1_000_000, temp.root, "mp4") } }
            }
            assertEquals(0, temp.root.list()!!.size)
        }
    }
}
