package io.github.muserooms.ui.standby

import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.homeState
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The parts of the home screen together: who makes room for whom. */
@RunWith(RobolectricTestRunner::class)
class StandbyScreenTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val state = MutableStateFlow(homeState.copy(previewTime = LocalDateTime.of(2030, 1, 1, 10, 9)))
    private val told = mutableListOf<String>()
    private val noGlass = object : CardGlass {
        override fun frost(card: FrameLayout, radius: Float, tint: Int) = card
        override fun forget(card: FrameLayout) = Unit
    }
    private val call = object : WidgetInCall {
        override val playerShown = false
        override fun showPlayer() { told += "player in the call" }
        override fun putPlayerAway() = Unit
        override fun forgetPlayer() = Unit
        override fun letGo(gone: WebView) = false
        override fun reload() = Unit
    }
    private val host = object : StandbyHost {
        override val conversing = false
        override var ringShown = false
        override val pageOpen = false
        override val noticesAllowed = true
        override var lastUsedMs = 0L
        override val lastTalk = "明日は晴れるよ"
        override val inCall = call
        override val sceneKey = 1L
        override fun cornerLuma(right: Boolean): Float? = null
        override fun used() = Unit
        override fun tapped(x: Float) = Unit
        override fun talk() { told += "talk" }
        override fun noticeTapped(tap: StandbyNotice.Tap) { told += tap.name }
        override fun render(st: MuseRoomsUiState) { told += "render" }
    }
    private val standby = StandbyScreen(screen.activity, screen.geo, noGlass, Fades(), scope, state,
        View(screen.activity), host).also { screen.show(it.view); it.followPreview(state.value); it.render(state.value, CALM); screen.settle() }

    @After
    fun done() {
        standby.release()
        scope.cancel()
    }

    private val clockShows get() = screen.texts().any { "10:09" in it }

    @Test
    fun `the talk card takes the clock's place, and gives it back`() {
        assertTrue(screen.texts().toString(), clockShows)
        standby.lookAtTalk(true)
        screen.settle()
        assertTrue(screen.texts().any { host.lastTalk in it })
        assertFalse(clockShows)
        assertTrue("the room pans for the card", "render" in told)
        standby.lookAtTalk(false)
        screen.settle()
        assertFalse(screen.texts().any { host.lastTalk in it })
        assertTrue(clockShows)
    }

    @Test
    fun `a tap on the talk card talks`() {
        standby.lookAtTalk(true)
        screen.settle()
        standby.talkCard.view.performClick()
        assertTrue("talk" in told)
    }

    @Test
    fun `a call hides the clock while it shows`() {
        host.ringShown = true
        standby.ringChanged()
        screen.settle()
        assertFalse(clockShows)
        host.ringShown = false
        standby.ringChanged()
        screen.settle()
        assertTrue(clockShows)
    }

    @Test
    fun `the clock steps aside for a drag and is back once it rests`() {
        standby.drag(true)
        screen.settle()
        assertTrue(standby.dragged)
        assertFalse(clockShows)
        standby.drag(false)
        screen.pass(1_500)
        assertFalse(standby.dragged)
        assertTrue(clockShows)
    }

    /** What the line asks for outside the home screen is for the whole screen to do. */
    @Test
    fun `the notice line passes its tap on`() {
        standby.render(state.value, StandbyFacts(outage = true, avatarWaited = false, roomless = false, hasScene = true))
        screen.settle()
        screen.tap(screen.activity.getString(R.string.standby_no_link))
        assertEquals(StandbyNotice.Tap.RECONNECT.name, told.last())
    }

    @Test
    fun `looking at a side ends the look at the talk card's`() {
        standby.lookAt(true)
        assertEquals(true, standby.side)
        standby.lookAtTalk(true)
        assertEquals(null, standby.side)
    }

    private companion object {
        val CALM = StandbyFacts(outage = false, avatarWaited = false, roomless = false, hasScene = true)
    }
}
