package io.github.muserooms.room

import io.github.muserooms.assertRefused
import io.github.muserooms.link.closedSession
import java.io.File
import kotlinx.coroutines.runBlocking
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
            VmFiles.alone { assertRefused("busy") { runBlocking { VmFiles.alone { } } } }
            assertEquals("free again", 1, VmFiles.alone { 1 })
        }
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
}
