package io.github.muserooms.ui.call

import io.github.muserooms.ui.standby.SideCard
import io.github.muserooms.widget.Widget
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallWidgetTest {
    private fun widget(name: String) = Widget(name, File(name), html = true, from = null, to = null, stamp = 1L)
    private val weather = widget("weather")
    private val memo = widget("memo")
    private val player = SideCard.Player
    private val all = listOf(memo, weather)

    @Test
    fun `only what Muse shows stands beside a conversation`() {
        assertEquals(SideCard.Page(weather), widgetInCall(true, null, "weather", all, null))
        assertNull(widgetInCall(true, null, null, all, null))
        assertNull("deleted meanwhile", widgetInCall(true, null, "gone", all, null))
        assertNull("not in a call", widgetInCall(false, null, "weather", all, null))
    }

    @Test
    fun `the player asked for comes first`() {
        assertEquals(player, widgetInCall(true, player, "weather", all, null))
    }

    @Test
    fun `one tapped away stays away`() {
        assertNull(widgetInCall(true, null, "weather", all, "weather"))
        assertNull(widgetInCall(true, player, "weather", all, player.name))
        assertEquals(SideCard.Page(weather), widgetInCall(true, null, "weather", all, "memo"))
    }
}
