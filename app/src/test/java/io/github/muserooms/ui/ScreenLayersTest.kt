package io.github.muserooms.ui

import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScreenLayersTest {
    private val root = FrameLayout(OnScreen().activity)
    private val layers = ScreenLayers(root)

    private fun add(layer: ScreenLayer, name: String) =
        layers.add(layer, View(root.context).apply { tag = name }, FrameLayout.LayoutParams(1, 1))
    private val lies get() = (0 until root.childCount).map { root.getChildAt(it).tag }

    @Test
    fun `each view lies where its layer says, whenever it is added`() {
        for (l in ScreenLayer.values().reversed()) add(l, l.name)
        assertEquals(ScreenLayer.values().map { it.name }, lies)
    }

    @Test
    fun `in one layer the later lies over the earlier`() {
        add(ScreenLayer.EDGE, "edge"); add(ScreenLayer.MARK, "mark"); add(ScreenLayer.MARK, "volume"); add(ScreenLayer.ROOM, "room")
        assertEquals(listOf("room", "mark", "volume", "edge"), lies)
    }

    /** What the owner has to answer or read may not lie under what moves behind it. */
    @Test
    fun `calls lie over the conversation, and the settings over calls`() {
        assertEquals(listOf(ScreenLayer.WIDGET_SCRIM, ScreenLayer.VIDEO, ScreenLayer.WINDOW, ScreenLayer.HOME, ScreenLayer.CONVERSATION, ScreenLayer.CALL_CARD, ScreenLayer.SETTINGS),
            listOf(ScreenLayer.SETTINGS, ScreenLayer.CALL_CARD, ScreenLayer.CONVERSATION, ScreenLayer.HOME, ScreenLayer.WINDOW, ScreenLayer.VIDEO, ScreenLayer.WIDGET_SCRIM).sorted())
    }
}
