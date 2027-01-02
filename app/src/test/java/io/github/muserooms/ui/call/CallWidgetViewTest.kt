package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.music.MusicState
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.screen.Box
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.glass.CardGlass
import io.github.muserooms.ui.standby.HomeLook
import io.github.muserooms.ui.standby.HomeScreen
import io.github.muserooms.ui.standby.MuseWidgets
import io.github.muserooms.ui.standby.MusicFront
import io.github.muserooms.ui.standby.MusicSource
import io.github.muserooms.ui.standby.NowPlayingCard
import io.github.muserooms.ui.standby.SideCard
import io.github.muserooms.ui.standby.WidgetCard
import io.github.muserooms.ui.standby.WidgetPages
import io.github.muserooms.widget.WidgetControls
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What Muse shows beside a conversation, on the screen. */
@RunWith(RobolectricTestRunner::class)
class CallWidgetViewTest {
    @get:Rule val disk = TemporaryFolder()
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private var inCall = true
    private var dimmed = 0
    private val noGlass = object : CardGlass {
        override fun frost(card: FrameLayout, radius: Float, tint: Int) = card
        override fun forget(card: FrameLayout) = Unit
    }
    private val home = object : HomeScreen {
        override val state = MuseRoomsUiState()
        override val callEngaged get() = inCall
        override val ringShown = false
        override val talkLook = false
        override val clear = true
        override val widgetShown: SideCard? = null
        override var lastInteractionMs = 0L
        override val pillTrace = ""
        override fun leaveTalkLook() = Unit
        override fun updateWidget() = Unit
        override fun render(st: MuseRoomsUiState) = Unit
        override fun showPlayerInCall() = Unit
        override fun putPlayerAwayInCall() = Unit
        override fun postDelayed(what: Runnable, ms: Long) = Unit
        override fun removeCallbacks(what: Runnable) = Unit
    }
    private val widgets = WidgetControls({ inCall }, FakePlayer(phone = false))
    private val song = object : MusicSource {
        override val state = MusicState(session = true, phoneConnected = true, playback = "playing", title = "Song", artist = "Singer")
        override val art: Bitmap? = null
        override val voicePaused = false
        override val stopping = false
        override var askedMs: Long? = null
        override fun previous() = Unit
        override fun togglePlay() = Unit
        override fun next() = Unit
        override fun playItem(index: Int) = Unit
    }
    private val player = NowPlayingCard(screen.activity, Box(0, 0, 448, 280), song, scope, { 0L }) {}
    private val pages = WidgetPages(screen.activity, scope, 448, {}, {})
    private val standby = WidgetCard(screen.activity, noGlass, pages, player, {}, {}, {}).also { screen.show(it.view) }
    private val music = MusicFront(song, MuseWidgets(widgets, NoticeControls()), home, HomeLook(), player, scope) { 0L }
    private val call = CallWidget(screen.activity, screen.geo, noGlass, Fades(), pages, standby, player, music, widgets, { inCall }, { dimmed++ })
        .also { screen.show(it.scrim); screen.show(it.view) }

    @Before
    fun files() {
        for (name in listOf("memo", "weather")) File(disk.root, name).apply { mkdirs() }.let { File(it, "index.html").writeText(name) }
        widgets.load(disk.root)
        assertEquals("the widgets are read", listOf("memo", "weather"), widgets.widgets.value.map { it.name }.sorted())
    }

    @After
    fun done() { call.destroy(); standby.destroy(); scope.cancel() }

    private fun muse(name: String) { widgets.showFor(name, 60); call.refresh(); screen.settle() }
    private fun saved(name: String) { widgets.saved(name); call.refresh(); screen.settle() }
    private val web get() = (0 until call.view.childCount).map(call.view::getChildAt).filterIsInstance<WebView>().singleOrNull()

    @Test
    fun `one Muse shows stands on the left, and the room steps back`() {
        muse("memo")
        assertEquals("memo", call.shown?.name)
        assertEquals(View.VISIBLE to 0f, call.view.visibility to call.view.translationX)
        assertEquals(screen.geo.widgetBox(full = false).x, call.view.left)
        assertEquals(View.VISIBLE, call.scrim.visibility)
        muse("weather")
        assertEquals("the room does not blink between two", 1, dimmed)
    }

    @Test
    fun `tapped away it stays away until the next conversation, also when Muse saves it again`() {
        muse("memo")
        call.view.performClick()
        screen.pass(1_000)
        assertNull(call.shown)
        assertNull("Muse's wish is over too", widgets.shown.value)
        assertEquals(View.GONE to View.GONE, call.view.visibility to call.scrim.visibility)
        saved("memo")
        assertNull(call.shown)
        inCall = false; call.refresh()
        inCall = true; saved("memo")
        assertEquals("memo", call.shown?.name)
    }

    @Test
    fun `tapped away and asked for again it is back`() {
        muse("memo")
        call.view.performClick()
        screen.pass(1_000)
        muse("memo")
        assertEquals("memo", call.shown?.name)
        assertEquals(View.VISIBLE to 0f, call.view.visibility to call.view.translationX)
    }

    @Test
    fun `with the conversation the widget and its page go`() {
        muse("memo")
        assertTrue(web != null)
        inCall = false
        call.refresh()
        screen.pass(1_000)
        assertNull(call.shown)
        assertNull(web)
    }

    /** Android can take the pages' renderer away. */
    @Test
    fun `a page that is of no use any more is let go, and made anew`() {
        muse("memo")
        val old = web!!
        assertFalse("another page", call.letGo(WebView(screen.activity)))
        assertTrue(call.letGo(old))
        call.view.removeView(old)
        call.reload()
        assertTrue(web != null && web !== old)
    }

    /** There is one player: beside the conversation, then back on the home screen. */
    @Test
    fun `the player is lent to the conversation and goes by itself`() {
        call.showPlayer()
        screen.settle()
        assertTrue(call.playerShown)
        assertSame(call.view, player.view.parent as ViewGroup)
        screen.pass(60_000)
        assertSame(standby.view, player.view.parent as ViewGroup)
    }

    @Test
    fun `asked for by name, the player stays as long as Muse said`() {
        song.askedMs = 30_000L
        call.showPlayer()
        screen.pass(25_000)
        assertTrue(call.playerShown)
        screen.pass(10_000)
        assertFalse(call.playerShown)
    }

    private fun touch(y: Float) {
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val at = SystemClock.uptimeMillis()
            MotionEvent.obtain(at, at, action, 3f, y, 0).let { call.view.dispatchTouchEvent(it); it.recycle() }
        }
        screen.settle()
    }

    /** A finger beside "next" means the button, not "away with it". */
    @Test
    fun `a button just missed does not put the player away, a tap above the buttons does`() {
        call.showPlayer()
        screen.pass(1_000)
        touch(player.buttonsTop + 5f)
        assertTrue(call.playerShown)
        touch(player.buttonsTop - 20f)
        assertFalse(call.playerShown)
        call.showPlayer()
        assertTrue("asked for again it is back", call.playerShown)
    }

    /** Or it would stand on the home screen after the conversation. */
    @Test
    fun `the player tapped away has used up the time Muse gave it`() {
        song.askedMs = 60_000L
        music.onAsked(1L)
        call.showPlayer()
        screen.pass(1_000)
        assertSame(SideCard.Player, music.entry())
        touch(player.buttonsTop - 20f)
        assertFalse(call.playerShown)
        assertNull(music.entry())
    }

    /** The row of buttons is the player's only: on a page it would be a part that cannot be tapped away. */
    @Test
    fun `a page goes wherever it is tapped`() {
        muse("memo")
        screen.pass(1_000)
        touch(player.buttonsTop + 5f)
        assertNull(call.shown)
    }

    @Test
    fun `while it is used the player stays`() {
        call.showPlayer()
        val ms = generateSequence(1_000L) { it + 1_000L }.first { screen.pass(1_000); !call.playerShown }
        call.showPlayer()
        screen.pass(ms - 2_000)
        touch(player.buttonsTop + 5f)
        screen.pass(3_000)
        assertTrue(call.playerShown)
    }
}
