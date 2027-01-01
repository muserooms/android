package io.github.muserooms.ui.standby

import android.graphics.Bitmap
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.MusicState
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.widget.Widget
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicFrontTest {
    private var now = 100_000L
    private val playing = MusicState(session = true, phoneConnected = true, playback = "playing", title = "Song", artist = "Singer")

    private val source = object : MusicSource {
        override var state = MusicState()
        override val art: Bitmap? = null
        override var voicePaused = false
        override var stopping = false
        override var askedMs: Long? = null
        override fun previous() = Unit
        override fun togglePlay() = Unit
        override fun next() = Unit
        override fun playItem(index: Int) = Unit
    }
    private val widgets = FakeWidgets()
    private val home = object : HomeScreen {
        override var state = MuseRoomsUiState()
        override var callEngaged = false
        override var ringShown = false
        override var talkLook = false
        override val clear = true
        override var widgetShown: Widget? = null
        override var lastInteractionMs = 0L
        override val pillTrace = ""
        var renders = 0
        var inCall = ""
        var due: Pair<Runnable, Long>? = null
        override fun leaveTalkLook() { talkLook = false }
        override fun updateWidget() = Unit
        override fun render(st: MuseRoomsUiState) { renders++ }
        override fun showPlayerInCall() { inCall = "shown" }
        override fun putPlayerAwayInCall() { inCall = "away" }
        override fun postDelayed(what: Runnable, ms: Long) { due = what to ms }
        override fun removeCallbacks(what: Runnable) { due = null }
    }
    private val look = HomeLook()
    private val page = object : MusicPage {
        override var queueShown = false
        override fun bind() = Unit
    }
    private val scope = CoroutineScope(Job() + kotlinx.coroutines.Dispatchers.Unconfined)
    private val music = MusicFront(source, widgets, home, look, page, File("cache"), scope) { now }

    @After fun stop() = scope.cancel()

    private fun plays(s: MusicState = playing) { source.state = s; music.onState(s) }

    /** The wait the card asked for passes. */
    private fun waitOver() {
        val (what, ms) = home.due!!
        home.due = null
        now += ms
        what.run()
    }

    @Test fun `music that starts brings its card over an earlier look, for a while`() {
        look.turn(HomeLook.Place.CENTRE); look.flipTo("weather"); home.talkLook = true
        plays()
        assertEquals(HomeLook.Place.USUAL, look.place)
        assertNull(look.pick)
        assertFalse(home.talkLook)
        assertEquals(NOW_PLAYING_NAME, music.entry()?.name)
        home.widgetShown = music.entry()
        waitOver()
        assertNull(music.entry())
        assertEquals(HomeLook.Place.CENTRE, look.place)
        // Still there to flip to.
        assertNotNull(music.entry(front = false))
    }

    @Test fun `a card in use stays`() {
        plays()
        home.widgetShown = music.entry()
        home.lastInteractionMs = now + 10_000L
        waitOver()
        assertNotNull(music.entry())
        assertEquals(HomeLook.Place.USUAL, look.place)
        assertNotNull(home.due)
    }

    @Test fun `the card does not go in the middle of a call`() {
        plays()
        home.widgetShown = music.entry()
        home.state = MuseRoomsUiState(callPhase = CallPhase.LISTENING)
        waitOver()
        assertNotNull(music.entry())
        home.state = MuseRoomsUiState()
        waitOver()
        assertEquals(HomeLook.Place.CENTRE, look.place)
    }

    @Test fun `a ringing phone's sound is not music`() {
        home.ringShown = true
        plays()
        assertNull(music.entry())
        assertFalse(music.playsInRoom)
        assertEquals("", music.notice())
    }

    @Test fun `the line names the track only while no card shows or is due`() {
        source.voicePaused = true  // so that it does not come forward
        plays()
        assertEquals("Song  ·  Singer", music.notice())
        music.bring()
        assertEquals("", music.notice())
        look.turn(HomeLook.Place.CENTRE)
        assertEquals("Song  ·  Singer", music.notice())
        home.widgetShown = music.entry(front = false)
        assertEquals("", music.notice())
    }

    @Test fun `the room's music loop rides out a short stop, but not a stop from here`() {
        plays()
        assertTrue(music.playsInRoom)
        plays(playing.copy(playback = "paused"))
        assertTrue(music.playsInRoom)
        now += 4_000L
        assertFalse(music.playsInRoom)
        plays()
        source.stopping = true
        assertFalse(music.playsInRoom)
    }

    @Test fun `paused by voice, the card goes and the centre shows`() {
        plays()
        home.widgetShown = music.entry()
        source.voicePaused = true
        source.state = playing.copy(playback = "paused")
        music.onVoicePaused(true)
        assertNull(music.entry())
        assertEquals(HomeLook.Place.CENTRE, look.place)
        assertEquals(now, home.lastInteractionMs)
    }

    @Test fun `asked for in a conversation with a time, it shows there and leaves with it`() {
        source.state = playing
        home.callEngaged = true
        source.askedMs = 60_000L
        music.onAsked(1L)
        assertEquals("shown", home.inCall)
        assertNotNull(music.entry())
        music.onPutAway(2L)
        assertEquals("away", home.inCall)
        assertNull(music.entry())
    }

    @Test fun `asked for, it takes the place of a left widget but not of a right one`() {
        source.state = playing
        widgets.all = listOf(widget("left"), widget("right", right = true))
        widgets.askedName = "right"
        music.onAsked(1L)
        assertEquals("right", widgets.askedName)
        widgets.askedName = "left"
        music.onAsked(2L)
        assertNull(widgets.askedName)
    }

    @Test fun `the playlist opens on the card, and a new track goes back to the details`() {
        plays()
        music.onQueueAsked(1L)
        assertTrue(page.queueShown)
        plays(playing.copy(title = "Another"))
        assertFalse(page.queueShown)
        assertEquals(MusicModel.CARD_FRONT_MS + 50, home.due!!.second)
    }

    @Test fun `nothing asked for yet changes nothing`() {
        look.flipTo("weather")
        music.onAsked(0L); music.onQueueAsked(0L); music.onPutAway(0L)
        assertEquals("weather", look.pick)
        assertFalse(page.queueShown)
    }
}

internal fun widget(name: String, right: Boolean = false) =
    Widget(name, File("$name.html"), html = true, from = null, to = null, stamp = 1L, right = right)

/** Widgets without a schedule: the one asked for shows, else the last one of a side when it is looked at. */
internal class FakeWidgets : WidgetSource {
    override var all = emptyList<Widget>()
    override var askedName: String? = null
    override fun hideAsked() { askedName = null }
    override fun current(nowMs: Long, now: LocalTime) = all.firstOrNull { it.name == askedName }
    override fun forSide(right: Boolean, nowMs: Long, now: LocalTime) =
        current(nowMs, now)?.takeIf { it.right == right } ?: stack(right).lastOrNull()
    override fun stack(right: Boolean) = all.filter { it.right == right }
}
