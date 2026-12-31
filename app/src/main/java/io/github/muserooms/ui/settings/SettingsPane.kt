package io.github.muserooms.ui.settings

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.muserooms.ui.common.SegmentedChoice
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.roundedBg

/** The groups down the left ([rail]); the chosen group's rows on the right ([scroll]), scrolling under the title. */
internal class SettingsPane(private val context: Context, private val onTouch: () -> Unit) {
    val rail = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = true }
    private val pages = mutableListOf<LinearLayout>()
    private val tabs = mutableListOf<LinearLayout>()
    private var body = LinearLayout(context)

    fun select(index: Int) {
        tabs.forEachIndexed { i, tab ->
            val on = i == index
            tab.background = if (on) roundedBg(0x1FFFFFFF, 16f) else null
            tab.alpha = if (on) 1f else 0.62f
        }
        scroll.removeAllViews()
        scroll.addView(pages[index], FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        scroll.scrollTo(0, 0)
    }

    /** Starts a group of rows, with its tab down the left; returns its place for [select]. */
    fun section(title: String, icon: Int): Int {
        val index = pages.size
        body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 40, 28)
        }
        pages += body
        val tab = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 0, 12, 0)
            addView(ImageView(context).apply { setImageResource(icon) }, LinearLayout.LayoutParams(26, 26))
            addView(context.label(title, 20, true).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { marginStart = 14 })
            setOnClickListener { onTouch(); select(index) }
        }
        tabs += tab
        rail.addView(tab, LinearLayout.LayoutParams(MATCH_PARENT, SETTINGS_TAB_H).apply { if (index > 0) topMargin = 4 })
        return index
    }

    fun row(title: String): LinearLayout {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            // A hairline between rows of a group, none above the first.
            background = android.graphics.drawable.LayerDrawable(arrayOf(
                android.graphics.drawable.ColorDrawable(0x1AFFFFFF))).apply { setLayerHeight(0, 1) }
        }
        line.addView(context.label(title, 22).apply { gravity = Gravity.CENTER_VERTICAL }, LinearLayout.LayoutParams(0, 72, 1f))
        body.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, 72))
        return line
    }

    private companion object {
        const val SETTINGS_TAB_H = 56
    }
}

/** A row's state under its name, in small grey type: the row grows to two lines. */
internal fun LinearLayout.status(): TextView {
    val title = getChildAt(0) as TextView
    removeViewAt(0)
    val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
    texts.addView(title.apply { gravity = Gravity.START }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    val state = context.label("", 16).apply {
        gravity = Gravity.START
        setTextColor(0xFFB4C1DF.toInt())
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    texts.addView(state, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = 2 })
    addView(texts, 0, LinearLayout.LayoutParams(0, 88, 1f))
    layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { height = 88 }
    return state
}

/** A button at the end of a row. */
internal fun LinearLayout.option(name: String, action: () -> Unit): TextView {
    val button = context.label(name, 19, true).apply {
        setPadding(24, 0, 24, 0)
        background = roundedBg(0x12FFFFFF, 24f, 0x2BFFFFFF, 1)
        setOnClickListener { action() }
    }
    addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, 48).apply { marginStart = 12 })
    return button
}

/** A button of a row that shows what is chosen, however long, on one line. */
internal fun LinearLayout.picker(action: () -> Unit): TextView = option("", action).apply {
    maxWidth = 520
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
}

internal fun LinearLayout.choice(names: List<String>, pick: (Int) -> Unit) = SegmentedChoice(context, names, pick).also {
    addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, SegmentedChoice.HEIGHT).apply { marginStart = 12 })
}
