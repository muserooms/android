package io.github.muserooms.ui.full

import android.view.View

/** Something that can have the whole screen in a [FullView]: a picture, a video, or whatever a feature brings along. */
internal interface FullContent {
    val view: View
    /** What it is, for those who cannot see it. */
    val title: String
    /** Its place among others one can go to from here; null when it stands alone. */
    val place: Place? get() = null
    /** It has left the screen: what it holds can go. */
    fun gone() {}

    /** The [at]-th, from 0, of [count]. */
    data class Place(val at: Int, val count: Int) {
        val hasPrevious get() = at > 0
        val hasNext get() = at < count - 1
    }
}
