package io.github.muserooms.ui.call

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.ui.common.canvasParams
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.standby.roundedOutline
import kotlin.math.hypot

/**
 * A conversation with video: Muse on white, over the whole screen. The white opens from a point where Muse stands,
 * and closes into it. Muse's still picture is there first; the live video takes its place at the same size.
 */
internal class VideoStage(context: Context, private val geo: ScreenGeometry, private val talk: TalkControls) {
    // Hidden, not gone: it keeps its size, which the opening circle needs.
    val view = FrameLayout(context).apply {
        setBackgroundColor(Color.WHITE)
        visibility = View.INVISIBLE
    }
    private val canvas = PictureBox(0f, 0f, geo.designW.toFloat(), geo.designH.toFloat())
    /** Where Muse stands: in the middle of the left side, clear of the window. */
    private val spot = PictureBox(geo.leftPaneX + (geo.glass.w - FIGURE) / 2f, (canvas.h - FIGURE) / 2f, FIGURE.toFloat(), FIGURE.toFloat())

    private val video = TextureView(context).apply { surfaceTextureListener = Frames() }
    /** The video ends close to Muse, and an arm may reach over its sides: they fade into the white. */
    private val sides = listOf(GradientDrawable.Orientation.LEFT_RIGHT, GradientDrawable.Orientation.RIGHT_LEFT).map { inward ->
        View(context).apply { background = GradientDrawable(inward, intArrayOf(Color.WHITE, 0x00FFFFFF)) }
    }
    private val cover = View(context).apply { setBackgroundColor(Color.WHITE) }
    private val picture = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val orb = museOrb(context).apply {
        outlineProvider = roundedOutline(FIGURE / 2f)
        clipToOutline = true
    }
    private val muse = FrameLayout(context).apply {
        addView(video, MATCH_PARENT, MATCH_PARENT)
        for (v in sides) place(v, 0, 0, SIDE, geo.designH)
        addView(cover, MATCH_PARENT, MATCH_PARENT)
        for (v in listOf(picture, orb)) place(v, spot.x.toInt(), spot.y.toInt(), FIGURE, FIGURE)
    }

    private var surface: Surface? = null
    /** The white is there, or opens. */
    var open = false
        private set
    private var opening: Animator? = null

    private var still: Bitmap? = null
    /** Where Muse is in [still]. */
    private var stillFigure: FigureBox? = null
    private var live = false
    private var videoW = 0
    private var videoH = 0
    private var place: PictureBox? = null
    /** Where Muse is in the live video; kept for the whole conversation, so its size never changes. */
    private var liveFigure: FigureBox? = null
    private var looks = 0

    init { view.addView(muse, geo.canvasParams(muse)) }

    /** Another conversation begins: nothing is known of its video. */
    fun reset() {
        live = false
        videoW = 0
        videoH = 0
        place = null
        liveFigure = null
        looks = 0
        // A look at the video goes through it: the next one is measured as it comes.
        whiten(null)
        for (v in listOf(cover, picture, orb)) { v.animate().cancel(); v.alpha = 1f }
    }

    /** [show]: a conversation with video is in view. */
    fun show(show: Boolean) {
        if (open == show) return
        open = show
        opening?.cancel()
        if (!view.isAttachedToWindow || view.width == 0) {
            view.visibility = if (show) View.VISIBLE else View.INVISIBLE
            return
        }
        // The canvas is centred on the screen, as large as fits.
        val x = view.width / 2f + (spot.x + spot.w / 2f - canvas.w / 2f) * minOf(view.width / canvas.w, view.height / canvas.h)
        val y = view.height / 2f
        val all = hypot(maxOf(x, view.width - x), y)
        view.visibility = View.VISIBLE
        opening = ViewAnimationUtils.createCircularReveal(view, x.toInt(), y.toInt(), if (show) 0f else all, if (show) all else 0f).apply {
            duration = if (show) OPEN_MS else CLOSE_MS
            interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { if (!open) view.visibility = View.INVISIBLE }
            })
            start()
        }
    }

    fun render(st: MuseRoomsUiState, picture: Bitmap?) {
        if (picture !== still) {
            still = picture
            stillFigure = picture?.let(::look)
            this.picture.setImageBitmap(picture)
        }
        this.picture.visibility = if (picture != null) View.VISIBLE else View.GONE
        orb.visibility = if (picture == null) View.VISIBLE else View.GONE
        if (picture == null) orb.updateState(st.callPhase, st.micRms)
        // The conversation moves to another chat: not the last frame of this one, but Muse's picture until the next video.
        if (live && !st.liveVideoActive && st.callPhase == CallPhase.CONNECTING) reset()
        live = st.liveVideoActive
        if (st.liveVideoWidth != videoW || st.liveVideoHeight != videoH) {
            videoW = st.liveVideoWidth
            videoH = st.liveVideoHeight
            // Another resolution of the same picture: Muse stays as it is.
            if (place != null) placeVideo(liveFigure)
        }
    }

    /** The microphone's level: only the orb needs it. */
    fun setLevel(st: MuseRoomsUiState, rms: Int) {
        if (open && orb.visibility == View.VISIBLE) orb.updateState(st.callPhase, rms)
    }

    fun release() {
        talk.showVideoOn(null)
        surface?.release()
        surface = null
    }

    private fun look(bitmap: Bitmap): FigureBox? {
        val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null else bitmap
        val small = Bitmap.createScaledBitmap(soft, LOOK, LOOK, true)
        return findFigure(LOOK, LOOK) { x, y -> small.getPixel(x, y) }.also { if (small !== bitmap) small.recycle() }
    }

    /** A new frame of the live video: the first ones tell how large Muse is in it. */
    private fun onFrame() {
        if (!live || place != null || videoW <= 0 || videoH <= 0) return
        val small = video.getBitmap(LOOK, LOOK) ?: return
        val found = findFigure(LOOK, LOOK) { x, y -> small.getPixel(x, y) }
        val white = whitening(LOOK, LOOK) { x, y -> small.getPixel(x, y) }
        small.recycle()
        looks++
        if (stillFigure != null && matched(found) == null && looks < LOOKS) return
        liveFigure = found
        Log.i("MuseRooms", "Live video ${videoW}x$videoH after $looks frames, Muse at $found, in the picture at $stillFigure, same size: ${matched(found) != null}")
        placeVideo(found)
        whiten(white)
        for (v in listOf(cover, picture, orb)) v.animate().alpha(0f).setDuration(SWAP_MS).start()
    }

    private fun matched(found: FigureBox?): PictureBox? {
        val bitmap = still ?: return null
        val target = fitIn(spot, bitmap.width, bitmap.height)?.part(stillFigure ?: return null) ?: return null
        return matchFigure(videoW, videoH, found ?: return null, target, fitIn(spot, videoW, videoH) ?: return null)
    }

    private fun placeVideo(found: FigureBox?) {
        val to = matched(found) ?: fitIn(spot, videoW, videoH) ?: return
        place = to
        video.setTransform(Matrix().apply {
            setScale(to.w / canvas.w, to.h / canvas.h)
            postTranslate(to.x, to.y)
        })
        sides[0].translationX = to.x
        sides[1].translationX = to.x + to.w - SIDE
    }

    private fun whiten(by: List<Float>?) = video.setLayerPaint(Paint().apply {
        if (by != null) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(by[0], by[1], by[2], 1f) })
    })

    private inner class Frames : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
            surface?.release()
            surface = Surface(st).also(talk::showVideoOn)
        }

        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
            release()
            return true
        }

        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = onFrame()
    }

    private companion object {
        /** The side of the square Muse's picture fits, in canvas units. */
        const val FIGURE = 420
        const val SIDE = 12
        const val OPEN_MS = 700L
        const val CLOSE_MS = 450L
        const val SWAP_MS = 200L
        /** Pictures are looked at this small, and the live video for this many frames at most. */
        const val LOOK = 128
        const val LOOKS = 24
    }
}
