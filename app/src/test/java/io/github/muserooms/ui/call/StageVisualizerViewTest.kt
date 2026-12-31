package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import io.github.muserooms.state.CallPhase
import io.github.muserooms.ui.OnScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The sign of who has the word: bars that follow the voice, three dots while Muse thinks, one dot else. */
@RunWith(RobolectricTestRunner::class)
class StageVisualizerViewTest {
    private val screen = OnScreen()
    private val view = StageVisualizerView(screen.activity).also { screen.show(it, 300, 160) }

    private fun drawn(phase: CallPhase, level: Int): Bitmap {
        repeat(10) { view.updateState(phase, level) }
        return Bitmap.createBitmap(300, 160, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    /** How many separate marks stand on the middle line. */
    private fun Bitmap.marks() = (1 until width).count { getPixel(it, height / 2) != 0 && getPixel(it - 1, height / 2) == 0 }
    private fun Bitmap.tall() = (0 until height).count { getPixel(width / 2, it) != 0 }

    @Test
    fun `while it listens five white bars grow with the voice`() {
        val quiet = drawn(CallPhase.LISTENING, 0)
        val loud = drawn(CallPhase.LISTENING, 1_800)
        assertEquals(5, quiet.marks())
        assertEquals(Color.WHITE, loud.getPixel(150, 80))
        assertTrue("${quiet.tall()} and ${loud.tall()}", loud.tall() > quiet.tall() * 2)
    }

    @Test
    fun `three dots while Muse thinks, and one while she speaks`() {
        assertEquals(3, drawn(CallPhase.THINKING, 0).marks())
        assertEquals(1, drawn(CallPhase.SPEAKING, 0).marks())
    }
}
