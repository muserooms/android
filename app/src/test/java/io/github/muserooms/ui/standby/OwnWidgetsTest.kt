package io.github.muserooms.ui.standby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OwnWidgetsTest {
    @get:Rule val tmp = TemporaryFolder()
    private var note = ""
    private val own by lazy { OwnWidgets(tmp.root, { note }) { "<text>" } }

    @Test fun `a note becomes a page with its words, not its tags`() {
        assertNull(own.memo())
        note = "Milk & <b>eggs</b>\nBread"
        val first = own.memo()!!
        assertTrue(first.file.readText().contains("Milk &amp; &lt;b&gt;eggs&lt;/b&gt;<br>Bread"))
        assertSame(first, own.memo())
        note = "Tea"
        assertNotEquals(first.stamp, own.memo()!!.stamp)
        note = " "
        assertNull(own.memo())
    }

    @Test fun `the how-to card is filled in once`() {
        val card = own.howTo()!!
        val page = card.file.readText()
        assertFalse(page.contains("{{"))
        assertTrue(page.contains("<h1>&lt;text&gt;</h1>"))
        assertSame(card, own.howTo()!!)
    }

    @Test fun `its name cannot be one Muse gives`() = assertEquals('#', own.howTo()!!.name.first())

    @Test fun `the page of a note goes with the note`() {
        note = "Dentist at 10"
        val page = own.memo()!!.file
        note = ""
        assertNull(own.memo())
        assertFalse(page.exists())
    }

    @Test fun `pages that Android cleared away are written again`() {
        note = "Tea"
        own.memo()!!.file.delete()
        own.howTo()!!.file.delete()
        assertTrue(own.memo()!!.file.readText().contains("Tea"))
        assertTrue(own.howTo()!!.file.isFile)
    }

    @Test fun `without room for a page there is no card`() {
        note = "Tea"
        val none = OwnWidgets(tmp.root.resolve("gone"), { note }) { "<text>" }
        assertNull(none.memo())
        assertNull(none.howTo())
    }
}
