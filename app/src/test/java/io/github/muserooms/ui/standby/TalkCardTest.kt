package io.github.muserooms.ui.standby

import android.view.View
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TalkCardTest {
    private val screen = OnScreen()
    private var taps = 0
    private val card = TalkCard(screen.activity) { taps++ }.also { screen.show(it.view, 448, 436) }

    @Test
    fun `it shows the last conversation, and a tap talks`() {
        card.show("What's the weather?\n\nSunny.", "Muse")
        screen.pass(1_000)
        assertTrue(screen.texts().toString(), screen.texts().any { "Sunny." in it })
        assertTrue("the hint names Muse", screen.texts().any { "Muse" in it })
        card.view.looksLike("talk-card")
        card.view.performClick()
        assertEquals(1, taps)
    }

    @Test
    fun `the next owner's card has nothing of the last one`() {
        card.show("a secret", "Muse")
        card.hide()
        screen.pass(1_000)
        assertEquals(View.GONE, card.view.visibility)
        card.show("", "Muse")
        screen.pass(1_000)
        assertFalse(screen.texts().toString(), screen.texts().any { "secret" in it })
    }
}
