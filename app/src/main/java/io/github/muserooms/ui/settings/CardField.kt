package io.github.muserooms.ui.settings

import android.content.Context
import android.graphics.Rect
import android.widget.EditText

/** A line to type in that asks for all of itself to stay above the keyboard. Android asks for the line of the cursor only. */
internal class CardField(context: Context) : EditText(context) {
    override fun getFocusedRect(r: Rect) = r.set(0, 0, width, height)

    override fun requestRectangleOnScreen(rectangle: Rect, immediate: Boolean): Boolean =
        super.requestRectangleOnScreen(Rect().also(::getFocusedRect), immediate)
}
