package io.github.muserooms.ui.status

import android.view.View
import io.github.muserooms.state.CallPhase
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MicHintTest {
    private val screen = OnScreen()
    private var state = homeState.copy(hardwareMicMuted = true)
    private val hint = MicHint(screen.activity, Fades()) { state }.also { screen.show(it.view, w = MIC_HINT_W, h = 43) }
    private val shows get() = hint.view.visibility == View.VISIBLE

    @Test
    fun `it goes by itself a moment after the tap`() {
        assertEquals(false, shows)
        hint.flash(); screen.pass(500)
        assertEquals(true, shows)
        hint.view.looksLike("mic-hint")
        assertEquals("all of it can be read", emptyList<String>(), screen.cutOff())
        screen.pass(4_000)
        assertEquals(false, shows)
    }

    @Test
    fun `in a call it stays, and goes when the microphone is on`() {
        state = state.copy(callPhase = CallPhase.LISTENING)
        hint.update(state); screen.pass(60_000)
        assertEquals(true, shows)
        state = state.copy(hardwareMicMuted = false)
        hint.update(state); screen.pass(500)
        assertEquals(false, shows)
    }
}
