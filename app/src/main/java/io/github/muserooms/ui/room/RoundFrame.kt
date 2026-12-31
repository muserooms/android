package io.github.muserooms.ui.room

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.R
import io.github.muserooms.screen.ScreenGeometry

/**
 * Muse's official avatar in a round frame, there until Muse has made a scene. Laid out in
 * design units and scaled to the screen from its top left corner.
 */
@SuppressLint("ViewConstructor") // Only made in code.
internal class RoundFrame(context: Context, private val geo: ScreenGeometry) : FrameLayout(context) {
    /** Behind the avatar (its media has a white background). */
    private val filled = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.WHITE)
        // A hairline, so the white frame still has an edge against the white wall and the floor.
        setStroke(2, 0x1F1B2338)
    }
    /** While the avatar is still coming: a faint ring on the white room. */
    private val ring = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0x0A1B2338)
        setStroke(3, 0x261B2338)
    }
    private val still = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    val video = TextureView(context).apply { isOpaque = false }
    /** Muse's mark, breathing in the ring while the avatar downloads. */
    private val mark = ImageView(context).apply {
        setImageResource(R.drawable.ic_wave)
        scaleType = ImageView.ScaleType.FIT_CENTER
        visibility = View.GONE
    }
    private val pulse = ObjectAnimator.ofFloat(mark, View.ALPHA, 1f, 0.3f).apply {
        duration = 900L
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
    }
    private var hidden = false

    init {
        background = filled
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setOval(0, 0, view.width, view.height)
        }
        clipToOutline = true
        visibility = View.GONE
        addView(still, LayoutParams(364, 364).apply { leftMargin = 18; topMargin = 36 })
        addView(video, LayoutParams(364, 364).apply { leftMargin = 18; topMargin = 36 })
        addView(mark, LayoutParams(112, 112).apply { gravity = Gravity.CENTER })
        pivotX = 0f
        pivotY = 0f
    }

    /** Puts the frame in its place in [room]. */
    fun addTo(room: FrameLayout) {
        val place = roundPlace(geo)
        scaleX = place.scale
        scaleY = place.scale
        room.addView(this, LayoutParams(CIRCLE, CIRCLE).apply { leftMargin = place.left; topMargin = place.top })
    }

    fun setStill(bitmap: Bitmap?) = still.setImageBitmap(bitmap)

    fun show(on: Boolean, waiting: Boolean) {
        visibility = if (on) View.VISIBLE else View.GONE
        val bg = if (waiting) ring else filled
        if (background !== bg) background = bg
        mark.visibility = if (waiting) View.VISIBLE else View.GONE
        // The frame is there whenever the ring waits in an empty room; with a scene nothing breathes.
        if (waiting && on) { if (!pulse.isStarted) pulse.start() }
        else if (pulse.isStarted) { pulse.cancel(); mark.alpha = 1f }
    }

    fun stopPulse() = pulse.cancel()

    /** Fades the frame out while something else shows Muse, and back in. */
    fun setHidden(on: Boolean) {
        if (hidden == on) return
        hidden = on
        animate().alpha(if (on) 0f else 1f).setDuration(280L).start()
    }

    /** Its left and right edge in the room, in px; also while it is not there, as before the avatar has come. */
    fun span(): Pair<Float, Float> {
        val from = (layoutParams as LayoutParams).leftMargin + translationX
        return from to from + CIRCLE * scaleX
    }
}
