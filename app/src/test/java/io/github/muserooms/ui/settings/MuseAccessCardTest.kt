package io.github.muserooms.ui.settings

import io.github.muserooms.FakeControls
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MuseAccessCardTest {
    private val screen = OnScreen()
    private val card = MuseAccessCard(screen.activity, MuseCards(screen.activity, screen.geo.scale) {}, FakeControls(homeState))

    @After
    fun done() = MuseReadGate.forgetOwner()

    @Test
    fun `what was allowed from now on can be taken back, each by itself`() {
        MuseReadGate.setAlways(MuseReads.LIGHT, true)
        card.show(); screen.settle()
        assertEquals(1, screen.texts().count { it == "今後も許可" })
        screen.tap("取り消す")
        assertFalse(MuseReads.LIGHT in MuseReadGate.always.value)
        assertEquals(0, screen.texts().count { it == "今後も許可" })
        assertFalse("nothing left to take back", "取り消す" in screen.texts())
    }

    /** They are only there on an Echo Show set up to take the phone's calls. */
    @Test
    fun `without the phone's calls there is nothing about contacts or recordings`() {
        card.show(); screen.settle()
        assertFalse(screen.texts().toString(), screen.texts().any { it == "連絡先" || it == "通話の録音" })
    }
}
