package io.github.muserooms.browser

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
    private val commands = BrowserCommands(SpaceControls, BrowserControls) { if (!paired) throw CommandFailure("unpaired", "not paired") }.all()

    @After fun close() { SpaceControls.show(); SpaceControls.close(); BrowserControls.reset() }

    /** What the browser on the screen does as pages come and go. */
    private fun follow(what: () -> Unit) { what(); BrowserControls.reset() }

    /** Muse could look at the page again by closing it and opening it anew, or by calling someone, which closes it. */
    @Test fun aSwitchThatIsOffStaysOffWhenMuseClosesThePage() {
        val ways = listOf({ commands.run("display.close_browser"); Unit }, SpaceControls::putAway)
        for (way in ways) {
            follow { commands.run("display.open_browser") }
            BrowserControls.takeOver()
            repeat(2) { follow(way) }
            follow { commands.run("display.open_browser") }
            assertFalse(BrowserControls.allowed.value)
            assertRefused("person_in_control") { commands.run("display.open_browser") }
            follow(SpaceControls::close)
            assertTrue("closed by the person", BrowserControls.allowed.value)
        }
    }

    @Test fun aSwitchThePersonPutOnIsOnWhenMuseOpensThePageAgain() {
        follow { commands.run("display.open_browser") }
        BrowserControls.takeOver()
        follow { commands.run("display.close_browser") }
        follow { commands.run("display.open_browser") }
        BrowserControls.handToMuse()
        follow { commands.run("display.close_browser") }
        follow { commands.run("display.open_browser") }
        assertTrue(BrowserControls.allowed.value)
    }

    @Test fun anAddressAPathOrWordsOpenAPage() {
        for ((asked, page) in listOf("" to WebAddress.HOME, "youtube.com" to "https://youtube.com", "/spaces" to "https://muse.ai/spaces")) {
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
