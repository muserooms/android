package io.github.muserooms.ui.settings

import io.github.muserooms.R
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.update.WhatsNew
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WhatsNewCardTest {
    private val screen = OnScreen()

    @Test
    fun `every version is listed with its day and its changes, and the card closes`() {
        WhatsNewCard(screen.activity, MuseCards(screen.activity, screen.geo.scale) {}).show(); screen.settle()
        val versions = WhatsNew.run { forPeople(read(screen.activity)) }.filter { it.released }
        val texts = screen.texts()
        assertTrue(versions.isNotEmpty())
        for (v in versions) assertTrue(v.name, screen.activity.versionAndDay(v.name, v.date) in texts)
        assertEquals("a dot for each change", WhatsNew.run { forPeople(read(screen.activity)) }.sumOf { it.changes.size }, texts.count { it == "•" })
        screen.tap(screen.activity.getString(R.string.cd_close))
        assertNull(screen.dialog)
    }
}
