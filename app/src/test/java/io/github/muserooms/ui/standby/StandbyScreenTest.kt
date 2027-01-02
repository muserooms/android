package io.github.muserooms.ui.standby

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.command.noWidgets
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.toNotice
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.glass.CardGlass
import io.github.muserooms.ui.homeState
import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The parts of the home screen together: who makes room for whom. */
@RunWith(RobolectricTestRunner::class)
class StandbyScreenTest {
    @get:Rule val disk = TemporaryFolder()
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val state = MutableStateFlow(homeState.copy(previewTime = LocalDateTime.of(2030, 1, 1, 10, 9)))
    private val told = mutableListOf<String>()
    private var allowed = true
    private val noGlass = object : CardGlass {
        override fun frost(card: FrameLayout, radius: Float, tint: Int) = card
        override fun forget(card: FrameLayout) = Unit
    }
    private val call = object : WidgetInCall {
        override val playerShown = false
        override fun showPlayer() { told += "player in the call" }
        override fun putPlayerAway() = Unit
        override fun forgetPlayer() { told += "forget the player" }
        override fun letGo(gone: WebView) = false
        override fun reload() = Unit
    }
    private val widgets = noWidgets()
    private val host = object : StandbyHost {
        override val conversing = false
        override var ringShown = false
        override val pageOpen = false
        override val wakeUnreadable = false
        override val notices = PhoneNotices({ null }) { null }
        override val music = FakePlayer(phone = false)
        override val widgets = this@StandbyScreenTest.widgets
        override val scheduled = NoticeControls()
        override val newerVersion: String? = null
        override val noticesAllowed get() = allowed
        override var lastUsedMs = 0L
        override val lastTalk = "明日は晴れるよ"
        override val inCall = call
        override val sceneKey = 1L
        override fun cornerLuma(right: Boolean): Float? = null
        override fun used() = Unit
        override fun tapped(x: Float) = Unit
        override fun talk() { told += "talk" }
        override fun noticeTapped(tap: StandbyNotice.Tap) { told += tap.name }
        override fun openWifi() { told += "Wi-Fi" }
        override fun render(st: MuseRoomsUiState) { told += "render" }
    }
    private val standby = StandbyScreen(screen.activity, screen.geo, noGlass, Fades(), scope, state, host).also { screen.show(it.view); it.followPreview(state.value); it.render(state.value, CALM); screen.settle() }

    /** All widgets' pages live in one renderer, and Android can take it away. */
    @Test
    fun `a page whose renderer is gone makes room for a new one`() {
        widgets(disk.root)
        standby.follow(scope); screen.settle()
        widgets.showFor("weather", 600); screen.pass(1_000)
        fun page(v: View): WebView? = v as? WebView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { page(g.getChildAt(it)) } }
        val old = page(standby.view)!!
        shadowOf(old).webViewClient.onRenderProcessGone(old, object : RenderProcessGoneDetail() {
            override fun didCrash() = false
            override fun rendererPriorityAtExit() = 0
        })
        assertTrue(shadowOf(old).wasDestroyCalled())
        screen.pass(120_000)
        val now = page(standby.view)
        assertTrue("another page", now != null && now !== old)
    }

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

    /** The offsets a swipe rests at: a side's widgets, Muse in the middle, the talk card. */
    @Test
    fun `where a swipe rests decides what shows`() {
        standby.snapped(230f); screen.settle()
        assertEquals("the left side's widgets", false, standby.side)
        standby.snapped(-230f); screen.settle()
        assertEquals(null, standby.side)
        assertTrue(standby.talkCard.open)
        standby.snapped(0f); screen.settle()
        assertFalse(standby.talkCard.open)
    }

    private fun widgets(dir: File) {
        for (name in listOf("memo", "weather")) File(dir, name).apply { mkdirs() }.let { File(it, "index.html").writeText(name) }
        widgets.load(dir)
    }

    @Test
    fun `a widget asked for by name comes over the talk card`() {
        widgets(disk.root)
        standby.follow(scope); screen.settle()
        standby.lookAtTalk(true); screen.settle()
        widgets.showFor("weather", 60); screen.settle()
        assertEquals("weather", standby.widget?.name)
        assertFalse(standby.talkCard.open)
        assertTrue("the player in a conversation makes room", "forget the player" in told)
        widgets.hideShown(); screen.pass(1_000)
        assertFalse(standby.widget?.name == "weather")
    }

    private fun fling(from: Float, to: Float) {
        val start = SystemClock.uptimeMillis()
        fun touch(y: Float, action: Int) = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, 100f, y, 0)
            .let { standby.card.view.dispatchTouchEvent(it); it.recycle() }
        touch(from, MotionEvent.ACTION_DOWN)
        for (i in 1..5) { screen.pass(10); touch(from + (to - from) * i / 5, MotionEvent.ACTION_MOVE) }
        touch(to, MotionEvent.ACTION_UP); screen.pass(1_500)
    }

    @Test
    fun `a swipe up or down on the card goes through the widgets of its side`() {
        widgets(disk.root)
        host.lastUsedMs = SystemClock.elapsedRealtime()
        standby.lookAt(false); screen.pass(1_000)
        val first = standby.widget?.name
        assertTrue("$first", first in listOf("memo", "weather"))
        fling(200f, 40f)
        val second = standby.widget?.name
        assertEquals("the other one", setOf("memo", "weather"), setOf(first, second))
        fling(40f, 200f)
        assertEquals("and back", first, standby.widget?.name)
        host.lastUsedMs = SystemClock.elapsedRealtime() - SIDE_LOOK_MS - 1
        standby.updateWidget(); screen.pass(1_000)
        assertEquals("a minute untouched ends it", null, standby.side)
        host.lastUsedMs = SystemClock.elapsedRealtime()
        standby.lookAt(false); screen.pass(1_000)
        fling(200f, 40f)
        assertEquals(second, standby.widget?.name)
        host.lastUsedMs = SystemClock.elapsedRealtime() - SIDE_LOOK_MS - 1
        standby.updateWidget(); screen.pass(1_000)
        host.lastUsedMs = SystemClock.elapsedRealtime()
        standby.lookAt(false); screen.pass(1_000)
        assertEquals("the next look begins with the first", first, standby.widget?.name)
    }

    /** Only a minute without a touch, or something new to show, ends it. */
    @Test
    fun `Muse chosen in the middle stays there, with no widget beside`() {
        widgets(disk.root)
        widgets.showFor("weather", 600)
        host.lastUsedMs = SystemClock.elapsedRealtime()
        standby.updateWidget(); screen.pass(1_000)
        assertEquals("weather", standby.widget?.name)
        standby.lookAtTalk(false); screen.pass(1_000)
        assertFalse(standby.card.up)
        standby.lookAt(null); screen.pass(1_000)
        assertFalse(standby.card.up)
    }

    @Test
    fun `there is always something to look at on the left, on the right only a widget made for it`() {
        assertTrue(standby.hasWidget(right = false))
        assertFalse(standby.hasWidget(right = true))
    }

    @Test
    fun `the phone's notices show only where they are allowed`() {
        val notice = PhoneNotice(1, "com.example.app", "Example", "Alex", "See you at ten").toNotice()
        standby.follow(scope)
        host.notices.sample(notice); screen.settle()
        assertTrue(standby.noticeSide != null)
        allowed = false
        standby.renderNotices(); screen.pass(1_000)
        assertEquals(null, standby.noticeSide)
    }

    private companion object {
        val CALM = StandbyFacts(outage = false, avatarWaited = false, roomless = false, hasScene = true)
    }
}
