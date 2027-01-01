package io.github.muserooms.ui.settings

import android.app.Activity
import android.graphics.Rect
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CardFieldTest {
    private val activity = Robolectric.setupActivity(Activity::class.java)
    private val field = CardField(activity).apply { layout(0, 0, 500, 52) }

    @Test
    fun `all of the field is to stay in view, not only the line of the cursor`() {
        assertEquals(Rect(0, 0, 500, 52), Rect().also(field::getFocusedRect))

        var asked: Rect? = null
        object : FrameLayout(activity) {
            override fun requestChildRectangleOnScreen(child: View, rectangle: Rect, immediate: Boolean): Boolean {
                asked = Rect(rectangle)
                return true
            }
        }.addView(field)
        val cursor = Rect(20, 10, 22, 40)
        field.requestRectangleOnScreen(cursor, false)
        assertEquals(Rect(0, 0, 500, 52), asked)
        assertEquals("the one who asks keeps its own", Rect(20, 10, 22, 40), cursor)
    }
}
