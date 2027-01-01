package io.github.muserooms.ui.standby

import java.time.LocalTime

/** Which widget the home screen shows, and which ones a swipe on it goes through. */
internal class WidgetStack(
    private val widgets: WidgetSource,
    /** The music card's entry, or null while there is none ([MusicFront.entry]). */
    private val music: (front: Boolean) -> SideCard?,
    private val memo: () -> SideCard?,
    private val howTo: () -> SideCard?,
) {
    /** The widget for this [look], before the owner's pick in the stack. */
    fun base(look: HomeLook, home: Boolean, cardAside: Boolean, nowMs: Long, now: LocalTime): SideCard? = when {
        !home -> null
        look.place == HomeLook.Place.CENTRE || cardAside -> null
        look.place == HomeLook.Place.RIGHT -> widgets.forSide(true, nowMs, now)?.let(SideCard::Page)
        look.place == HomeLook.Place.LEFT -> left(nowMs, now)
        // What was asked for last comes first: a widget shown by name, then the music.
        else -> asked(nowMs, now) ?: music(true) ?: widgets.current(nowMs, now)?.let(SideCard::Page) ?: memo()
    }

    /** The one the owner flipped to on the side of [base], else [base]. */
    fun picked(base: SideCard?, pick: String?): SideCard? =
        base?.let { b -> pick?.let { p -> onSide(b.right).firstOrNull { it.name == p } } ?: b }

    /** One side's stack; on the left the now-playing card and the memo card (display.card's note) come first. */
    fun onSide(right: Boolean): List<SideCard> =
        if (right) widgets.stack(true).map(SideCard::Page)
        // Before Muse has made any widget, the how-to card comes last in the stack (after the music card).
        else listOfNotNull(music(false), memo()) + widgets.stack(false).map(SideCard::Page) + listOfNotNull(howToWhenEmpty())

    /** The next (1) or previous (-1) one after [shown] on its side, or null when it is alone there. */
    fun neighbour(shown: SideCard, dir: Int): SideCard? {
        val list = onSide(shown.right)
        if (list.size < 2) return null
        val i = list.indexOfFirst { it.name == shown.name }.coerceAtLeast(0)
        return list[(i + dir + list.size) % list.size]
    }

    /** The widget Muse asked for with widget.show, while it is due. */
    private fun asked(nowMs: Long, now: LocalTime): SideCard? =
        widgets.current(nowMs, now)?.takeIf { w -> widgets.askedName == w.name }?.let(SideCard::Page)

    /** The left side's widget: the phone's music, one Muse asked for there, the side's widget, or the memo. */
    fun left(nowMs: Long, now: LocalTime): SideCard? =
        music(false) ?: asked(nowMs, now)?.takeIf { !it.right }
            ?: widgets.forSide(false, nowMs, now)?.let(SideCard::Page) ?: memo() ?: howToWhenEmpty()

    /** With no widget at all yet, the left side shows one that says how to get them. */
    private fun howToWhenEmpty(): SideCard? =
        if (widgets.stack(false).isNotEmpty() || widgets.stack(true).isNotEmpty()) null else howTo()
}
