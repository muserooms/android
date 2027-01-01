package io.github.muserooms.ui.full

import android.content.Context
import android.view.View
import io.github.muserooms.screen.ScreenGeometry

/**
 * The place on the screen where one feature at a time can show something as large as the screen is. A feature calls [show] with its
 * [FullContent] and its [Asker]; whoever needs the screen for something else calls [close], and the feature hears of it.
 */
internal class FullPage(context: Context, geo: ScreenGeometry, private val onChanged: () -> Unit) {
    /** The feature whose content shows. */
    interface Asker {
        /** It is to go: the button, Back, a call that comes, a screen nobody uses. Ends with [hide]. */
        fun close()
        /** To the one before (-1) or after (1). */
        fun step(by: Int) {}
    }

    private var asker: Asker? = null
    val isOpen get() = asker != null

    private val full = FullView(context, geo, object : FullView.Host {
        override fun close() = this@FullPage.close()
        override fun step(by: Int) { asker?.step(by) }
    })
    val view: View = full.apply { visibility = View.GONE }
    private val empty = Runnable { full.show(null) }

    fun show(content: FullContent, by: Asker) {
        view.removeCallbacks(empty)
        val before = asker
        asker = by
        if (before != null && before !== by) before.close()
        full.show(content)
        onChanged()
    }

    /** What [by] showed is over; nothing happens when another has the place already. */
    fun hide(by: Asker) {
        if (asker !== by) return
        asker = null
        // It stays while the page fades out.
        view.postDelayed(empty, FADE_MS)
        onChanged()
    }

    fun close() { asker?.close() }

    fun release() {
        view.removeCallbacks(empty)
        full.show(null)
    }

    private companion object { const val FADE_MS = 420L }
}
