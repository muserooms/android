package io.github.muserooms.room

import io.github.muserooms.assertRefused
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.run
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Muse opens and closes the browser on the screen. */
class BrowserCommandsTest {
    private var paired = true
    private val commands = SpaceControls.commands { if (!paired) throw CommandFailure("unpaired", "not paired") }

    @After fun close() = SpaceControls.close()

    @Test fun anAddressAPathOrWordsOpenAPage() {
        for ((asked, page) in listOf("" to SpaceControls.HOME, "youtube.com" to "https://youtube.com", "/spaces" to "https://muse.ai/spaces")) {
            assertEquals(page, commands.run("display.open_browser", "url" to asked).getString("opened"))
            assertEquals(page, SpaceControls.open.value?.url)
        }
    }

    /** Else the screen would stay on the page the owner went on to. */
    @Test fun theSamePageAskedForAgainOpensAgain() {
        commands.run("display.open_browser")
        val first = SpaceControls.open.value
        commands.run("display.open_browser")
        assertNotEquals(first, SpaceControls.open.value)
    }

    @Test fun closingTellsWhetherOneWasOpen() {
        commands.run("display.open_browser")
        assertTrue(commands.run("display.close_browser").getBoolean("closed"))
        assertNull(SpaceControls.open.value)
        assertFalse(commands.run("display.close_browser").getBoolean("closed"))
    }

    @Test fun whatCannotBeShownOrComesFromAnotherMuseOpensNothing() {
        assertRefused("invalid_params") { commands.run("display.open_browser", "url" to "file:///data") }
        paired = false
        assertRefused("unpaired") { commands.run("display.open_browser") }
        assertNull(SpaceControls.open.value)
    }
}
