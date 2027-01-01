package io.github.muserooms

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A feature uses only what stands below it, so it can be read, tested and taken out without what is above. */
class LayersTest {
    /** From the bottom up; the folders of one line do not use each other. */
    private val layers = listOf(
        setOf("base", "device", "state"),
        setOf("ask", "audio", "browser", "kiosk", "screen", "voice", "words"),
        setOf("files", "music", "sensor"),
        setOf("room", "widget"),
        setOf("link", "wake"),
        setOf("notice"),
        setOf("phone"),
        setOf("talk"),
        setOf("update"),
        setOf("command"),
        // The app itself: it makes the parts, shows them and takes the commands of ADB.
        setOf("admin", "service", "ui"),
    )
    private val app = layers.last()

    /** Android calls these by the name of a class of the app, which has to stay where it is. */
    private val exceptions = setOf("base/AppScreen.kt -> ui", "music/MediaControls.kt -> service", "update/AppUpdater.kt -> service")

    private val root = File("src/main/java/io/github/muserooms")
    private fun folders() = root.listFiles { f -> f.isDirectory }!!.map { it.name }.toSet()

    private fun used(file: File): Set<String> = file.readLines().filterNot { it.startsWith("package ") }
        .flatMap { line -> USE.findAll(line).map { it.groupValues[1] } }.toSet()

    @Test fun everyFolderHasItsPlace() = assertEquals(folders().sorted(), layers.flatten().sorted())

    @Test fun nothingUsesWhatIsAboveOrBesideIt() {
        val wrong = folders().minus(app).flatMap { folder ->
            val below = layers.takeWhile { folder !in it }.flatten().toSet() + folder
            File(root, folder).walk().filter { it.extension == "kt" }.flatMap { file ->
                used(file).filter { it in folders() && it !in below }.map { "${file.relativeTo(root)} -> $it" }
            }
        }
        assertEquals(exceptions.sorted(), wrong.sorted())
    }

    @Test fun theCheckSeesImportsAndFullNames() {
        assertTrue("service" in used(File(root, "music/MediaControls.kt")))
        assertEquals(setOf("ui"), USE.findAll("val a = io.github.muserooms.ui.MainActivity()").map { it.groupValues[1] }.toSet())
    }

    private companion object { val USE = Regex("""io\.github\.muserooms\.([a-z]+)\.""") }
}
