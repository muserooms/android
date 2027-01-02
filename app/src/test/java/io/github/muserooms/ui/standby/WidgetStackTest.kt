package io.github.muserooms.ui.standby

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetStackTest {
    private val widgets = FakeWidgets()
    private var musicFront: SideCard? = null
    private var musicThere: SideCard? = null
    private var memo: SideCard? = null
    private val stack = WidgetStack(widgets, { front -> if (front) musicFront else musicThere }, { memo }, { page("how to") })
    private val look = HomeLook()
    private fun page(name: String) = SideCard.Page(widget(name))

    private fun base(home: Boolean = true, aside: Boolean = false) = stack.base(look, home, aside, 0L, LocalTime.NOON)?.name

    @Test fun `asked for comes first, then the music, then the note`() {
        memo = page("memo")
        assertEquals("memo", base())
        musicFront = SideCard.Player
        assertEquals(SideCard.Player.name, base())
        widgets.all = listOf(widget("weather"))
        widgets.askedName = "weather"
        assertEquals("weather", base())
    }

    @Test fun `nothing off the home screen, in the centre or beside the talk card`() {
        memo = page("memo")
        assertNull(base(home = false))
        assertNull(base(aside = true))
        look.turn(HomeLook.Place.CENTRE)
        assertNull(base())
    }

    @Test fun `a side that was tapped shows its own widget`() {
        widgets.all = listOf(widget("weather"), widget("news", right = true))
        look.turn(HomeLook.Place.RIGHT)
        assertEquals("news", base())
        look.turn(HomeLook.Place.LEFT)
        assertEquals("weather", base())
        musicThere = SideCard.Player
        assertEquals(SideCard.Player.name, base())
    }

    @Test fun `before the first widget the left says how to get one`() {
        assertEquals("how to", stack.left(0L, LocalTime.NOON)?.name)
        assertEquals(listOf("how to"), stack.onSide(false).map { it.name })
        widgets.all = listOf(widget("news", right = true))
        assertNull(stack.left(0L, LocalTime.NOON))
        assertEquals(emptyList<SideCard>(), stack.onSide(false))
    }

    @Test fun `a swipe goes round the stack of its side`() {
        musicThere = SideCard.Player; memo = page("memo")
        widgets.all = listOf(widget("weather"), widget("news", right = true))
        assertEquals(listOf(SideCard.Player.name, "memo", "weather"), stack.onSide(false).map { it.name })
        assertEquals("memo", stack.neighbour(musicThere!!, 1)?.name)
        assertEquals("weather", stack.neighbour(musicThere!!, -1)?.name)
        assertNull(stack.neighbour(SideCard.Page(widgets.all[1]), 1))
    }

    @Test fun `the picked one shows while it is there`() {
        memo = page("memo")
        widgets.all = listOf(widget("weather"))
        assertEquals("weather", stack.picked(memo, "weather")?.name)
        assertEquals("memo", stack.picked(memo, "gone")?.name)
        assertNull(stack.picked(null, "weather"))
    }
}
