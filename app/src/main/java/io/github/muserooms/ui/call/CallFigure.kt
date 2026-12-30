package io.github.muserooms.ui.call

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.ui.Fades
import io.github.muserooms.ui.StageVisualizerView
import io.github.muserooms.ui.place
import io.github.muserooms.ui.standby.roundedOutline
import kotlinx.coroutines.flow.StateFlow

/** How much to scale each side of a view so that a video stretched to fill it keeps its shape; null while a size is unknown. */
internal data class FitScale(val x: Float, val y: Float)

internal fun aspectFit(viewW: Float, viewH: Float, videoW: Int, videoH: Int): FitScale? {
    if (viewW <= 0f || viewH <= 0f || videoW <= 0 || videoH <= 0) return null
    val video = videoW.toFloat() / videoH.toFloat()
    val view = viewW / viewH
    return if (video > view) FitScale(1f, view / video) else FitScale(video / view, 1f)
}

/**
 * Muse in a round frame beside the conversation: the live video, else the still picture, else an orb
 * that moves with the voice. Only for a video call, or when there is no figure in the room.
 */
internal class CallFigure(
    context: Context,
    private val fades: Fades,
    private val state: StateFlow<MuseRoomsUiState>,
    private val talk: TalkControls,
) {
    val view = FrameLayout(context).apply {
        outlineProvider = roundedOutline(210f)
        clipToOutline = true
        visibility = View.GONE
    }
    private var surface: Surface? = null
    private var videoW = 0
    private var videoH = 0

    private val video = TextureView(context).apply {
        visibility = View.GONE
        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                surface?.release()
                val surf = Surface(st)
                surface = surf
                talk.showVideoOn(surf)
                fitVideo()
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = fitVideo()

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                release()
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }
    private val videoCover = View(context).apply { setBackgroundColor(Color.WHITE) }
    private val picture = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setBackgroundColor(Color.WHITE)
    }
    private val orb = StageVisualizerView(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 396f
            setGradientCenter(.65f, .28f)
            colors = intArrayOf(0xFFD3FFF7.toInt(), 0xFF47C9D6.toInt(), 0xFF6158C7.toInt(), 0xFFFFABAF.toInt())
        }
    }

    init {
        val videoBackdrop = View(context).apply { setBackgroundColor(Color.WHITE) }
        view.addView(videoBackdrop, MATCH_PARENT, MATCH_PARENT)
        view.place(video, 35, 35, 350, 350)
        view.addView(videoCover, MATCH_PARENT, MATCH_PARENT)
        view.place(picture, 19, 38, 382, 382)
        view.addView(orb, MATCH_PARENT, MATCH_PARENT)
    }

    /** The size of the next live video is not known yet. */
    fun reset() {
        videoW = 0
        videoH = 0
    }

    /** [still]: Muse's picture, if any. [hasScene]: Muse has a room to stand in. */
    fun render(st: MuseRoomsUiState, still: Bitmap?, hasScene: Boolean) {
        // TextureView only creates its surface while VISIBLE, so a cover hides it until live video starts.
        val live = st.videoCallEnabled && st.liveVideoActive
        video.visibility = if (st.videoCallEnabled) View.VISIBLE else View.GONE
        videoCover.visibility = if (live) View.GONE else View.VISIBLE
        if (live && st.liveVideoWidth > 0 && st.liveVideoHeight > 0 &&
            (st.liveVideoWidth != videoW || st.liveVideoHeight != videoH)) {
            videoW = st.liveVideoWidth
            videoH = st.liveVideoHeight
            fitVideo()
        }
        // In a voice call Muse is the figure in the room; the round frame is only for live video
        // or when there is no avatar to show.
        val inRoom = !st.videoCallEnabled && (hasScene ||
            (st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia))
        fades.fade(view, !inRoom)
        val showStill = !live && still != null
        if (showStill) picture.setImageBitmap(still)
        picture.visibility = if (showStill) View.VISIBLE else View.GONE
        val visualize = !inRoom && !live && !showStill
        orb.visibility = if (visualize) View.VISIBLE else View.GONE
        if (visualize) orb.updateState(st.callPhase, state.value.micRms)
    }

    /** The microphone's level, 25 times a second in a call: only the orb needs it. */
    fun setLevel(rms: Int) {
        if (orb.visibility == View.VISIBLE) orb.updateState(state.value.callPhase, rms)
    }

    fun release() {
        talk.showVideoOn(null)
        surface?.release()
        surface = null
    }

    private fun fitVideo() {
        val w = video.width.toFloat()
        val h = video.height.toFloat()
        val fit = aspectFit(w, h, videoW, videoH) ?: return
        video.setTransform(Matrix().apply { setScale(fit.x, fit.y, w / 2f, h / 2f) })
    }
}
