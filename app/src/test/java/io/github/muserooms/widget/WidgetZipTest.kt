package io.github.muserooms.widget

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class WidgetZipTest {
    private val dir: File = Files.createTempDirectory("widget-zip").toFile()

    @After fun cleanUp() { dir.deleteRecursively() }

    private fun zip(vararg entries: Pair<String, String>): File {
        val f = File(dir, "w.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            for ((name, body) in entries) { z.putNextEntry(ZipEntry(name)); z.write(body.toByteArray()); z.closeEntry() }
        }
        return f
    }

    private fun refused(code: String, block: () -> Unit) {
        try { block(); fail("expected $code") } catch (e: CommandFailure) { assertEquals(code, e.code) }
    }

    @Test fun unpacksIndexAndFiles() {
        val out = WidgetZip.unpack(zip("index.html" to "<p>hi</p>", "js/app.js" to "1", "data.json" to "{}"), dir)
        assertTrue(File(out, "index.html").isFile)
        assertTrue(File(out, "js/app.js").isFile)
    }

    @Test fun liftsASingleFolder() {
        val out = WidgetZip.unpack(zip("news/index.html" to "x", "news/data.json" to "{}"), dir)
        assertTrue(File(out, "index.html").isFile)
        assertTrue(File(out, "data.json").isFile)
    }

    @Test fun refusesPathsThatClimbOut() {
        refused("invalid_zip") { WidgetZip.unpack(zip("index.html" to "x", "../evil.txt" to "x"), dir) }
        assertTrue(!File(dir.parentFile, "evil.txt").exists())
    }

    @Test fun needsAnIndex() {
        refused("no_index") { WidgetZip.unpack(zip("page.html" to "x"), dir) }
        assertTrue(dir.listFiles()!!.none { it.name.startsWith(".incoming") })
    }
}
