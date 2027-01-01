package io.github.muserooms.ui.standby

import io.github.muserooms.widget.Widget

/** What the card beside Muse can show. */
internal sealed interface SideCard {
    /** Tells it from the others of its stack. */
    val name: String
    /** On the right of Muse, with the clock; else on the left. */
    val right: Boolean
    /** The whole side column in place of the clock. */
    val full: Boolean

    /** A widget: a page or a picture. */
    data class Page(val widget: Widget) : SideCard {
        override val name get() = widget.name
        override val right get() = widget.right
        override val full get() = widget.full
    }

    /** The player of the phone's music, drawn by the app ([NowPlayingCard] keeps it up to date). */
    data object Player : SideCard {
        /** Widget names Muse gives cannot hold "#". */
        override val name = "#now_playing"
        override val right = false
        override val full = false
    }

    /** The same card with the same content: nothing to load. */
    fun same(other: SideCard?): Boolean = name == other?.name && (this as? Page)?.widget?.stamp == (other as? Page)?.widget?.stamp
}
