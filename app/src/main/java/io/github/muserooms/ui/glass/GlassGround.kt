package io.github.muserooms.ui.glass

import android.view.View

/** What lies behind the cards, and shows through their glass. */
internal interface GlassGround {
    val view: View
    /** Where the scene is drawn in [view], or null while there is none. */
    fun sceneBox(): SceneBox?
    /** One design unit of the cards in screen px. */
    val cardScale: Float
}
