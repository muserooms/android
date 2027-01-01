package io.github.muserooms.ui.common

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.OnScreen
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The same layout on a larger Echo Show: drawn larger, not laid out anew. */
@RunWith(RobolectricTestRunner::class)
class ScaledLayersTest {
    private val screen = OnScreen()
    private val view = View(screen.activity)

    @Test
    fun `on the Echo Show 5 nothing is scaled`() {
        assertEquals(MATCH_PARENT, screen.geo.canvasParams(view).width)
        assertEquals(1f, view.scaleX)
    }

    @Test
    fun `on a larger screen a layer fills it from the top left corner`() {
        val large = ScreenGeometry(1280, 800)
        val params = large.canvasParams(view)
        assertEquals(1280f, params.width * view.scaleX, 2f)
        assertEquals(800f, params.height * view.scaleY, 2f)
        assertEquals(0f to 0f, view.pivotX to view.pivotY)
        val card = View(screen.activity)
        FrameLayout(screen.activity).addView(card, large.scaledParams(card, 100, 50, 300, 200))
        (card.layoutParams as FrameLayout.LayoutParams).let { assertEquals(listOf(large.px(100), large.px(50), 300, 200), listOf(it.leftMargin, it.topMargin, it.width, it.height)) }
        assertEquals(large.scale, card.scaleX)
    }
}
