package io.github.muserooms.ui.mark

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.View
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MUSE_BLUE
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MuseMarkTest {
    private val screen = OnScreen()
    private val art = MarkArt(screen.activity)
    private val mark = MuseMark(screen.activity, art) { homeState }.also { screen.show(it.view, 56, 56) }

    @After
    fun done() = mark.release()

    private fun shows(st: MuseRoomsUiState) { mark.update(st, shown = true); screen.pass(700) }
    private val picture get() = (mark.view.drawable as BitmapDrawable).bitmap

    /** The mean colour of what is drawn; the soft shadow around it does not count. */
    private fun colour(b: Bitmap = picture): Triple<Int, Int, Int> {
        val drawn = (0 until 56 * 56).map { b.getPixel(it % 56, it / 56) }.filter { Color.alpha(it) > 180 }
        assertTrue("${drawn.size} pixels are drawn", drawn.size > 20)
        return Triple(drawn.sumOf(Color::red) / drawn.size, drawn.sumOf(Color::green) / drawn.size, drawn.sumOf(Color::blue) / drawn.size)
    }

    @Test
    fun `blue with Muse there, grey without`() {
        shows(homeState)
        colour().let { (r, _, b) -> assertTrue("$r $b", b > r + 60) }
        assertEquals(1f, mark.view.alpha)
        mark.view.looksLike("mark-ready")
        shows(homeState.copy(linkConnected = false, networkUp = false))
        colour().let { (r, _, b) -> assertTrue("$r $b", b - r < 30) }
        assertEquals(0.7f, mark.view.alpha)
        mark.view.looksLike("mark-offline")
    }

    @Test
    fun `a microphone that is off shows in red, quietly in grey`() {
        shows(homeState.copy(hardwareMicMuted = true))
        colour().let { (r, _, b) -> assertTrue("$r $b", r > b + 60) }
        mark.view.looksLike("mark-mic-off")
        shows(homeState.copy(hardwareMicMuted = true, micMuteQuiet = true))
        colour().let { (r, _, b) -> assertTrue("$r $b", r - b < 30) }
    }

    @Test
    fun `at work a band of light moves over it`() {
        mark.update(homeState.copy(callPhase = CallPhase.THINKING), shown = true)
        val first = picture
        screen.pass(700)
        assertNotSame(first, picture)
    }

    /** It is not cut off in the middle. */
    @Test
    fun `after work the band runs off the end, and the mark stands still`() {
        mark.update(homeState.copy(callPhase = CallPhase.THINKING), shown = true)
        mark.update(homeState, shown = true)
        val frames = art.sweep(MUSE_BLUE, MARK_GLOW).toList()
        assertTrue("still on its way", picture in frames)
        screen.pass(3_000)
        assertFalse(picture in frames)
    }

    @Test
    fun `while it listens a loud room fills it with light`() {
        shows(homeState.copy(callPhase = CallPhase.LISTENING))
        val quiet = colour()
        repeat(10) { mark.setLevel(3_000) }
        assertTrue("$quiet, then ${colour()}", colour().first > quiet.first + 40)
    }

    @Test
    fun `it is away where it is not wanted`() {
        mark.update(homeState, shown = false)
        assertEquals(View.GONE, mark.view.visibility)
    }
}
