package io.github.muserooms.widget

import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A widget is replaced in one go, or stays as it was. */
class WidgetStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var store: WidgetStore

    @Before fun start() { store = WidgetStore(temp.newFolder("widgets")) }

    private fun page(text: String) = temp.newFile().apply { writeText(text) }
    private fun zip(vararg files: Pair<String, String>) = temp.newFile().also { f ->
        ZipOutputStream(f.outputStream()).use { z -> files.forEach { (name, text) -> z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray()) } }
    }

    /** Hidden ones too: nothing may be left behind. */
    private fun saved() = store.dir.walkTopDown().filter { it.isFile }.associate { it.relativeTo(store.dir).path to it.readText() }

    @Test
    fun `each form takes the place of the one before`() {
        store.putFile("board", page("one"), "html")
        store.putFile("board", page("two"), "htm")
        assertEquals(mapOf("board.htm" to "two"), saved())
        assertEquals(2, store.putZip("board", zip("index.html" to "three", "old.js" to "x")))
        assertEquals(mapOf("board/index.html" to "three", "board/old.js" to "x"), saved())
        store.putZip("board", zip("index.html" to "four"))
        assertEquals(mapOf("board/index.html" to "four"), saved())
        store.putFile("board", page("five"), "html")
        assertEquals(mapOf("board.html" to "five"), saved())
    }

    @Test
    fun `what cannot be kept leaves the one there was`() {
        store.putZip("board", zip("index.html" to "one"))
        assertThrows(CommandFailure::class.java) { store.putFile("board", File(temp.root, "never-arrived"), "html") }
        assertThrows(CommandFailure::class.java) { store.putZip("board", zip("readme.txt" to "no page")) }
        assertEquals(mapOf("board/index.html" to "one"), saved())
    }

    /** A file in its way, which a folder cannot replace. */
    @Test
    fun `a zip that cannot take its place leaves nothing half done`() {
        File(store.dir, "board").writeText("in the way")
        File(store.dir, ".before-board").mkdirs()
        store.putZip("board", zip("index.html" to "one"))
        assertEquals(mapOf("board/index.html" to "one"), saved())
    }
}
