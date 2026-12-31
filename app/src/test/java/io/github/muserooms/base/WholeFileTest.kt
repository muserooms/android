package io.github.muserooms.base

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A file is replaced whole or not at all. */
class WholeFileTest {
    @get:Rule val temp = TemporaryFolder()
    private val file by lazy { File(temp.root, "kept.json") }

    @Test fun theNewTextTakesThePlaceOfTheOld() {
        assertTrue(file.replaceWith("old"))
        assertTrue(file.replaceWith("new"))
        assertEquals("new", file.readText())
        assertEquals(listOf("kept.json"), temp.root.list()!!.toList())
    }

    @Test fun whatCannotBeSavedLeavesTheOldAndNothingElse() {
        file.writeText("old")
        // The place for the new text is taken.
        File(temp.root, ".kept.json.tmp/in the way").mkdirs()
        assertFalse(file.replaceWith("new"))
        assertEquals("old", file.readText())
    }

    @Test fun aFileThatIsGoneReplacesNothing() {
        file.writeText("old")
        assertFalse(File(temp.root, "gone").becomes(file))
        assertEquals("old", file.readText())
    }
}
