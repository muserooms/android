package io.github.muserooms.ui.settings

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import io.github.muserooms.R
import io.github.muserooms.ui.common.MUSE_BLUE
import io.github.muserooms.ui.common.MuseCard
import io.github.muserooms.ui.common.MuseCards

/** A card with a list to choose one from: a touch chooses, and the card goes. */
internal class ChoiceCard(private val activity: Activity, private val cards: MuseCards) {
    /** [checked]: the one in use, or -1. [note] stands in place of an empty list. [more]: another button, and what it does. */
    fun show(title: String, choices: List<String>, checked: Int, note: String? = null, more: Pair<String, () -> Unit>? = null, onChosen: (Int) -> Unit): Dialog {
        val card = cards.card(560)
        card.text(title, 24, bold = true)
        fun button(text: String, action: () -> Unit) = card.button(text, false) { card.dialog.dismiss(); action() }
        val buttons = listOfNotNull(more?.let { (text, action) -> button(text, action) }, button(activity.getString(R.string.dialog_cancel)) {}).toTypedArray()
        if (choices.isEmpty()) {
            card.text(note.orEmpty(), 19, 0xD9FFFFFF.toInt(), top = 14)
            card.buttons(*buttons)
            return card.show(cancelable = true)
        }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        choices.forEachIndexed { i, choice ->
            list.addView(row(card, choice, i == checked) { cards.onTouch(); card.dialog.dismiss(); onChosen(i) }, LinearLayout.LayoutParams(MATCH_PARENT, card.s(ROW)))
        }
        showList(activity, card, list, minOf(ROWS * ROW + ROW / 2, choices.size * ROW), *buttons)
        // The one in use is in view, with the one before it.
        (list.parent as ScrollView).let { it.post { it.scrollTo(0, card.s((checked - 1).coerceAtLeast(0) * ROW)) } }
        return card.dialog
    }

    private fun row(card: MuseCard, text: String, on: Boolean, action: () -> Unit) = RadioButton(activity).apply {
        this.text = text
        isChecked = on
        maxLines = 1
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, card.s(20).toFloat())
        buttonTintList = ColorStateList.valueOf(if (on) MUSE_BLUE else 0x99FFFFFF.toInt())
        setPadding(card.s(14), 0, 0, 0)
        setOnClickListener { action() }
    }

    private companion object {
        const val ROW = 54
        /** Shown at once, with half of the next to tell that there is more. */
        const val ROWS = 4
    }
}
