package io.github.muserooms.ui.standby

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.music.MusicPreview
import io.github.muserooms.music.MusicState
import io.github.muserooms.screen.Box
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NowPlayingCardTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val samples = PreviewSamples.of(Locale.JAPANESE)
    private val asked = CopyOnWriteArrayList<String>()
    private var touched = 0L
    private val music = object : MusicSource {
        override var state = MusicPreview.state(samples, SystemClock.elapsedRealtime())
        override var art: Bitmap? = MusicPreview.art()
        override val voicePaused = false
        override val stopping = false
        override val askedMs: Long? = null
        override fun previous() { asked += "previous" }
        override fun togglePlay() { asked += "toggle" }
        override fun next() { asked += "next" }
        override fun playItem(index: Int) { asked += "item $index" }
    }
    private val card = NowPlayingCard(screen.activity, Box(0, 0, 448, 280), music, scope, { touched }) { touched = SystemClock.elapsedRealtime() }
        .also { it.view.visibility = View.VISIBLE; screen.show(it.view, 448, 280) }

    @After
    fun done() = scope.cancel()

    private fun shows(state: MusicState) { music.state = state; card.bind(); screen.settle() }

    @Test
    fun `it shows the track, and its buttons reach the player`() {
        shows(music.state)
        assertTrue(screen.texts().toString(), screen.texts().containsAll(listOf(samples.songs[2], samples.artist, "3:45")))
        card.view.looksLike("music-playing")
        for (button in listOf("前の曲", "一時停止", "次の曲")) screen.tap(button)
        screen.until { asked.size == 3 }
        assertEquals(setOf("previous", "toggle", "next"), asked.toSet())
    }

    @Test
    fun `paused, the button plays`() {
        shows(music.state.copy(playback = "paused"))
        screen.tap("再生")
        screen.until { asked.isNotEmpty() }
    }

    /** Between two tracks the phone sends no title for a moment. */
    @Test
    fun `the title stays for a moment without one, and not for good`() {
        shows(music.state)
        val gone = music.state.copy(title = null, playback = "paused")
        shows(gone)
        assertTrue(samples.songs[2] in screen.texts())
        screen.pass(4_000)
        shows(gone)
        assertFalse(samples.songs[2] in screen.texts())
    }

    @Test
    fun `up next takes the track's place, and leaves by itself`() {
        shows(music.state)
        screen.tap("次に再生")
        screen.pass(1_000)
        assertTrue(card.queueShown)
        screen.tap("${samples.songs[3]}  ${samples.artist}")
        screen.until { asked.isNotEmpty() }
        assertEquals("counted from 1", listOf("item 4"), asked)
        screen.pass(10 * 60_000)
        shows(music.state)
        assertFalse(card.queueShown)
    }

    /** An iPhone may send another playlist than the one that plays. */
    @Test
    fun `a playlist without this track is not offered`() {
        shows(music.state.copy(title = "Something else", activeQueueId = null))
        assertTrue(runCatching { screen.tap("次に再生") }.isFailure)
    }
}
