package io.github.muserooms.ui.standby

import io.github.muserooms.widget.Widget
import java.time.LocalTime

/** Which widget the home screen shows, and which ones a swipe on it goes through. */
internal class WidgetStack(
    private val widgets: WidgetSource,
    /** The music card's entry, or null while there is none ([MusicFront.entry]). */
    private val music: (front: Boolean) -> Widget?,
    private val memo: () -> Widget?,
    private val howTo: () -> Widget?,
) {
    /** The widget for this [look], before the owner's pick in the stack. */
    fun base(look: HomeLook, home: Boolean, cardAside: Boolean, nowMs: Long, now: LocalTime): Widget? = when {
        !home -> null
        look.place == HomeLook.Place.CENTRE || cardAside -> null
        look.place == HomeLook.Place.RIGHT -> widgets.forSide(true, nowMs, now)
        look.place == HomeLook.Place.LEFT -> left(nowMs, now)
        // What was asked for last comes first: a widget shown by name, then the music.
        else -> asked(nowMs, now) ?: music(true) ?: widgets.current(nowMs, now) ?: memo()
    }

    /** The one the owner flipped to on the side of [base], else [base]. */
    fun picked(base: Widget?, pick: String?): Widget? =
        base?.let { b -> pick?.let { p -> onSide(b.right).firstOrNull { it.name == p } } ?: b }

    /** One side's stack; on the left the now-playing card and the memo card (display.card's note) come first. */
    fun onSide(right: Boolean): List<Widget> =
        if (right) widgets.stack(true)
        // Before Muse has made any widget, the how-to card comes last in the stack (after the music card).
        else listOfNotNull(music(false), memo()) + widgets.stack(false) + listOfNotNull(howToWhenEmpty())

    /** The next (1) or previous (-1) one after [shown] on its side, or null when it is alone there. */
    fun neighbour(shown: Widget, dir: Int): Widget? {
        val list = onSide(shown.right)
        if (list.size < 2) return null
        val i = list.indexOfFirst { it.name == shown.name }.coerceAtLeast(0)
        return list[(i + dir + list.size) % list.size]
    }

    /** The widget Muse asked for with widget.show, while it is due. */
    private fun asked(nowMs: Long, now: LocalTime): Widget? =
        widgets.current(nowMs, now)?.takeIf { w -> widgets.askedName == w.name }

    /** The left side's widget: the phone's music, one Muse asked for there, the side's widget, or the memo. */
    fun left(nowMs: Long, now: LocalTime): Widget? =
        music(false) ?: asked(nowMs, now)?.takeIf { !it.right }
            ?: widgets.forSide(false, nowMs, now) ?: memo() ?: howToWhenEmpty()

    /** With no widget at all yet, the left side shows one that says how to get them. */
    private fun howToWhenEmpty(): Widget? =
        if (widgets.stack(false).isNotEmpty() || widgets.stack(true).isNotEmpty()) null else howTo()
}
