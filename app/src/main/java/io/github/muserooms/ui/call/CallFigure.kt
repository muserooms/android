package io.github.muserooms.ui.call

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.ui.Fades
import io.github.muserooms.ui.StageVisualizerView
import io.github.muserooms.ui.place
import io.github.muserooms.ui.standby.roundedOutline
import kotlinx.coroutines.flow.StateFlow

/** Stands for Muse where there is no picture of it: moves with the voice. */
internal fun museOrb(context: Context) = StageVisualizerView(context).apply {
    background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        gradientType = GradientDrawable.RADIAL_GRADIENT
        gradientRadius = 396f
        setGradientCenter(.65f, .28f)
        colors = intArrayOf(0xFFD3FFF7.toInt(), 0xFF47C9D6.toInt(), 0xFF6158C7.toInt(), 0xFFFFABAF.toInt())
    }
}

/**
 * Muse in a round frame beside a conversation without video, when there is no figure in the room: the still
 * picture, else an orb.
 */
internal class CallFigure(context: Context, private val fades: Fades, private val state: StateFlow<MuseRoomsUiState>) {
    val view = FrameLayout(context).apply {
        outlineProvider = roundedOutline(210f)
        clipToOutline = true
        setBackgroundColor(Color.WHITE)
        visibility = View.GONE
    }
    private val picture = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val orb = museOrb(context)

    init {
        view.place(picture, 19, 38, 382, 382)
        view.addView(orb, MATCH_PARENT, MATCH_PARENT)
    }

    /** [still]: Muse's picture, if any. [hasScene]: Muse has a room to stand in. */
    fun render(st: MuseRoomsUiState, still: Bitmap?, hasScene: Boolean) {
        val elsewhere = st.videoCallEnabled || hasScene || (st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia)
        fades.fade(view, !elsewhere)
        if (still != null) picture.setImageBitmap(still)
        picture.visibility = if (still != null) View.VISIBLE else View.GONE
        val visualize = !elsewhere && still == null
        orb.visibility = if (visualize) View.VISIBLE else View.GONE
        if (visualize) orb.updateState(st.callPhase, state.value.micRms)
    }

    /** The microphone's level, 25 times a second in a call: only the orb needs it. */
    fun setLevel(rms: Int) {
        if (orb.visibility == View.VISIBLE) orb.updateState(state.value.callPhase, rms)
    }
}
