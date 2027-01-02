package io.github.muserooms.ui.standby

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SideCardTest {
    private val weather = widget("weather")

    /** Muse has saved it again: the page on the screen is the old one. */
    @Test fun `a widget with new content is not the same card`() {
        val card = SideCard.Page(weather)
        assertTrue(card.same(SideCard.Page(weather.copy())))
        assertFalse(card.same(SideCard.Page(weather.copy(stamp = weather.stamp + 1))))
        assertFalse(card.same(SideCard.Page(widget("memo"))))
        assertFalse(card.same(null))
    }

    @Test fun `the player is the same whatever it plays`() {
        assertTrue(SideCard.Player.same(SideCard.Player))
        assertFalse(SideCard.Player.same(SideCard.Page(weather)))
    }
}
