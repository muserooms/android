package io.github.muserooms.ui.standby

import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.widget.Widget

/** What the cards of the home screen read from the screen they stand on, and ask of it. */
internal interface HomeScreen {
    val state: MuseRoomsUiState
    /** The conversation's screen is up. */
    val callEngaged: Boolean
    /** The call card is up: the widgets and the music stay away. */
    val ringShown: Boolean
    /** The owner slid Muse left to the talk card. */
    val talkLook: Boolean
    /** No page and no notice keeps the widgets away. */
    val clear: Boolean
    /** The widget on the card now. */
    val widgetShown: Widget?
    /** When the owner last used the screen (elapsedRealtime). */
    var lastInteractionMs: Long
    /** What the notice pill shows, for the debug log. */
    val pillTrace: String

    fun leaveTalkLook()
    fun updateWidget()
    fun render(st: MuseRoomsUiState = state)
    fun showPlayerInCall()
    fun putPlayerAwayInCall()
    fun postDelayed(what: Runnable, ms: Long)
    fun removeCallbacks(what: Runnable)
}

/** The clock, the date and Muse, which make room for a widget. */
internal interface HomeChrome {
    /** The owner drags the scene, or it still settles after a drag. */
    val dragging: Boolean
    fun move(right: Boolean, full: Boolean)
    fun applyClockVisibility()
}

/** How long a side the owner tapped stays in view untouched. */
internal const val SIDE_LOOK_MS = 60_000L

/** What was chosen to look at on the home screen, over what would show by itself. */
internal class HomeLook {
    /** The side the owner tapped to look at (true: right), or null for the usual view. */
    var side: Boolean? = null
    /** The owner dragged Muse back to the centre: no widget, even one scheduled now, for a while. */
    var centre = false
    /** The widget picked by flipping the stack, until the owner leaves it for a while. */
    var pick: String? = null
}
