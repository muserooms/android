package io.github.muserooms.ui.standby

/** What the home screen was turned to, over what would show by itself. Nothing but this decides it; [StandbyWidgets] lets it end. */
internal class HomeLook {
    enum class Place {
        /** What is due by itself. */
        USUAL,
        /** The widgets of a side. */
        LEFT, RIGHT,
        /** Muse in the middle: no widget, not even one scheduled now. */
        CENTRE,
    }

    var place = Place.USUAL
        private set
    /** The widget flipped to in the stack of a side. */
    var pick: String? = null
        private set

    /** The side it is turned to (true: right), or null for the usual view or the middle. */
    val side: Boolean? get() = when (place) {
        Place.RIGHT -> true
        Place.LEFT -> false
        else -> null
    }

    /** To another place; the widget flipped to stays for when its side shows again. */
    fun turn(to: Place) { place = to }

    /** To another place, from its first widget on. */
    fun turnAnew(to: Place) {
        turn(to)
        pick = null
    }

    fun flipTo(widget: String) { pick = widget }
    fun unflip() { pick = null }
}
