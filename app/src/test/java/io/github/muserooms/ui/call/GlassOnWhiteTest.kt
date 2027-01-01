package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.standby.WIDGET_GLASS_TINT
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A card made for the room, on the white of Muse's video. */
@RunWith(RobolectricTestRunner::class)
class GlassOnWhiteTest {
    private val screen = OnScreen()
    private val root = FrameLayout(screen.activity).apply { setBackgroundColor(Color.WHITE) }.also { screen.show(it, 100, 100) }

    /** As the real glass: the room, and the tint over it. */
    private fun card(tint: Int) = FrameLayout(screen.activity).apply {
        for (c in listOf(Color.GREEN, tint)) addView(View(context).apply { setBackgroundColor(c) }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.removeAllViews(); root.addView(this, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }
    private fun colour(): Int {
        screen.settle()
        return Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }.getPixel(50, 50)
    }

    @Test
    fun `the room shows through until it stands on white, and after`() {
        val glass = GlassOnWhite(card(0x33000000), Color.WHITE)
        val room = colour()
        assertTrue(Color.green(room) > 150 && Color.red(room) < 10)
        glass.on = true
        assertEquals("only white and the tint", Color.red(colour()), Color.green(colour()))
        glass.on = false
        assertEquals(room, colour())
    }

    /** The two stand side by side. */
    @Test
    fun `a widget has the colour of the conversation beside it`() {
        GlassOnWhite(card(0x8C10162A.toInt()), Color.WHITE).on = true
        val conversation = colour()
        GlassOnWhite(card(WIDGET_GLASS_TINT), CallWidget.ON_WHITE).on = true
        val widget = colour()
        for (part in listOf(Color::red, Color::green, Color::blue)) assertTrue("${part(conversation)} and ${part(widget)}", abs(part(conversation) - part(widget)) <= 2)
    }
}
