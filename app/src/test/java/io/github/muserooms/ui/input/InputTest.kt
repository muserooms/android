package io.github.muserooms.ui.input

import android.view.KeyEvent
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.talking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopButtonTest {
    private val button = TopButton()
    private fun down(at: Long, repeat: Int = 0) = button.shortPress(KeyEvent.ACTION_DOWN, repeat, at) { false }
    private fun up(at: Long) = button.shortPress(KeyEvent.ACTION_UP, 0, at) { false }

    @Test
    fun `a short press counts when the button comes up`() {
        assertFalse(down(1_000))
        assertTrue(up(1_300))
        assertFalse("once", up(1_310))
    }

    @Test
    fun `holding it to turn the mic off does not put the screen to rest`() {
        down(1_000)
        // The key repeats while it is held: that is not a new press.
        for (i in 1..20) assertFalse(down(1_000 + i * 50L, repeat = i))
        assertFalse(up(2_050))
    }
}

class BackStepTest {
    private fun back(st: MuseRoomsUiState = homeState, pin: Boolean = false, settings: Boolean = false, page: Boolean = false) =
        BackStep.of(st, pin, settings, page)

    @Test
    fun `it closes what is on top, one at a time`() {
        val call = talking(CallPhase.LISTENING)
        assertEquals(BackStep.CLOSE_PIN, back(call, pin = true, settings = true, page = true))
        assertEquals(BackStep.CLOSE_SETTINGS, back(call, settings = true, page = true))
        assertEquals(BackStep.PAGE_BACK, back(call, page = true))
        assertEquals(BackStep.HANG_UP, back(call))
    }

    @Test
    fun `the home screen never leaves`() = assertEquals(BackStep.STAY, back())

    @Test
    fun `setup is left only when it is done`() {
        assertEquals(BackStep.LEAVE_SETUP, back(homeState.copy(setupOverrideStep = 2)))
        assertEquals(BackStep.SYSTEM, back(homeState.copy(isPaired = false)))
        assertEquals(BackStep.SYSTEM, back(homeState.copy(setupOverrideStep = 1, hasSdkToken = false)))
    }
}

class RoomTapTest {
    /** Muse stands at 300 to 600 on a screen 960 wide. */
    private fun tap(
        x: Float, st: MuseRoomsUiState = homeState, callOpen: Boolean = false, card: Boolean = false,
        talk: Boolean = false, side: Boolean? = null, widgets: Set<Boolean> = emptySet(),
    ) = RoomTap.of(st, callOpen, x, { 300f to 600f }, { card }, talk, side) { it in widgets }

    private val left = 100f
    private val muse = 450f
    private val right = 800f

    @Test
    fun `on Muse it talks, beside Muse it looks to that side`() {
        assertEquals(RoomTap.Muse, tap(muse))
        assertEquals(RoomTap.Side(false), tap(left, widgets = setOf(false)))
        assertEquals(RoomTap.Side(true), tap(right, widgets = setOf(true)))
    }

    @Test
    fun `a second tap on the same side brings the view back, one on the other turns`() {
        val both = setOf(true, false)
        assertEquals(RoomTap.Side(null), tap(left, side = false, widgets = both))
        assertEquals(RoomTap.Side(null), tap(right, side = true, widgets = both))
        assertEquals(RoomTap.Side(false), tap(left, side = true, widgets = both))
    }

    @Test
    fun `a side with nothing to show keeps the view, but the right has the talk card`() {
        assertEquals(RoomTap.Side(null), tap(left))
        assertEquals(RoomTap.TalkCard(show = true), tap(right))
    }

    @Test
    fun `any tap beside Muse puts the talk card away`() {
        assertEquals(RoomTap.TalkCard(show = false), tap(left, talk = true, widgets = setOf(false)))
        assertEquals(RoomTap.TalkCard(show = false), tap(right, talk = true, widgets = setOf(true)))
        assertEquals("on Muse it still talks", RoomTap.Muse, tap(muse, talk = true))
    }

    @Test
    fun `in a call it opens the conversation, and then cuts in`() {
        val call = talking(CallPhase.SPEAKING)
        for (x in listOf(left, muse, right)) {
            assertEquals(RoomTap.OpenCall, tap(x, call))
            assertEquals(RoomTap.Interrupt, tap(x, call, callOpen = true))
        }
    }

    @Test
    fun `a call's card keeps the talk card behind it away`() = assertEquals(RoomTap.Nothing, tap(right, card = true))

    @Test
    fun `nothing in the setup`() = assertEquals(RoomTap.Nothing, tap(muse, homeState.copy(isPaired = false)))
}

class TalkTapTest {
    @Test
    fun `a tap talks, and with the mic off shows where to turn it on`() {
        assertEquals(TalkTap.START, TalkTap.of(homeState))
        val muted = homeState.copy(hardwareMicMuted = true)
        assertEquals(TalkTap.MIC_HINT, TalkTap.of(muted))
        assertEquals(TalkTap.MIC_HINT, TalkTap.of(muted.copy(errorSeverity = ErrorSeverity.NETWORK_WARNING)))
    }

    @Test
    fun `no second call, and none that could not reach Muse`() {
        assertEquals(TalkTap.NOTHING, TalkTap.of(talking(CallPhase.LISTENING)))
        assertEquals(TalkTap.NOTHING, TalkTap.of(homeState.copy(errorSeverity = ErrorSeverity.AUTH_REQUIRED)))
    }
}

class SwipeTest {
    @Test
    fun `each place a swipe rests at shows one thing`() {
        val looks = SwipeLook.stops(widgetShift = 230f, callShift = 235f).map(SwipeLook::at)
        assertEquals(listOf(
            SwipeLook(side = false, centre = false, talkCard = false),
            SwipeLook(side = null, centre = true, talkCard = false),
            SwipeLook(side = null, centre = false, talkCard = true),
        ), looks)
    }

    private val drag = HomeDrag()

    @Test
    fun `a drag that springs back keeps the widget away until the scene is still`() {
        drag.begin()
        assertTrue(drag.holds(5_000))
        drag.end()
        assertFalse(drag.settle(5_000))
        assertTrue(drag.holds(5_300))
        assertFalse(drag.holds(5_520))
    }

    @Test
    fun `a swipe to a widget shows it at once`() {
        drag.begin()
        drag.snapped()
        drag.end()
        assertTrue(drag.settle(5_000))
        assertFalse(drag.holds(5_000))
        drag.begin()
        drag.end()
        assertFalse("only for that swipe", drag.settle(9_000))
    }
}
