package io.github.muserooms.ui

import android.view.View
import android.widget.FrameLayout

/** What lies over what on the screen, from the bottom to the top. This list alone decides it; [ScreenPlan] says what shows. */
internal enum class ScreenLayer {
    ROOM,
    /** The room darkens at rest. */
    REST_SHADE,
    /** The room steps back behind a widget and the conversation beside it. Under [VIDEO]: on a darkened white the window would not stand out. */
    WIDGET_SCRIM,
    /** A conversation with video: Muse on white. */
    VIDEO,
    /** The frosted window under the contents of the conversation, the call card and the talk card. */
    WINDOW,
    /** The clock, the widgets, the talk card. */
    HOME,
    /** The captions, and a widget beside them. */
    CONVERSATION,
    /** A call, or the question whether to make one. Not a part of the home screen: it is there in a conversation, too. */
    CALL_CARD,
    HANG_UP,
    SETUP,
    PAGE,
    /** Muse's mark, the hint at the microphone's button and the volume. */
    MARK,
    /** A picture, or what else has the whole screen: over the mark, as nothing of the room is left then. */
    FULL,
    NOTICES,
    SETTINGS,
    /** The light around the edge. */
    EDGE,
    REST_SCRIM,
    RESULT,
}

/** Puts each view into [root] at its [ScreenLayer], whatever the order they are added in. */
internal class ScreenLayers(private val root: FrameLayout) {
    private val layers = mutableListOf<ScreenLayer>()

    /** Over what the same layer has already. */
    fun add(layer: ScreenLayer, view: View, params: FrameLayout.LayoutParams) {
        val at = layers.count { it <= layer }
        root.addView(view, at, params)
        layers.add(at, layer)
    }
}
